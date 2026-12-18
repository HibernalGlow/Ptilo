import 'dart:convert';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 下载后自动联动动作的触发时机。
enum PtiloDownloadPostActionTrigger {
  onComplete('on_complete'),
  onEnqueue('on_enqueue');

  const PtiloDownloadPostActionTrigger(this.storageValue);

  final String storageValue;

  static PtiloDownloadPostActionTrigger fromStorage(String raw) {
    final normalized = raw.trim().toLowerCase();
    if (normalized == onEnqueue.storageValue || normalized == 'onenqueue') {
      return onEnqueue;
    }
    return onComplete;
  }
}

/// 后台下载调度与下载自动联动（收藏 / 留存 / Emoji / 稍后再看）配置。
class PtiloDownloadAutomationConfig {
  const PtiloDownloadAutomationConfig({
    this.maxConcurrent = 3,
    this.backgroundMaxRetries = 2,
    this.silentBackground = false,
    this.autoBookmark = false,
    this.autoKeep = false,
    this.autoWatchLater = false,
    this.autoReact = false,
    this.autoReactEmojiIds = const [],
    this.trigger = PtiloDownloadPostActionTrigger.onComplete,
    this.applyOnSaveWhileReading = false,
  });

  static const String maxConcurrentKey = 'download.concurrent';
  static const String backgroundMaxRetriesKey = 'download.backgroundMaxRetries';
  static const String silentBackgroundKey = 'download.silentDownload';
  static const String autoBookmarkKey = 'download.autoBookmarkOnDownload';
  static const String autoKeepKey = 'download.autoKeepOnDownload';
  static const String autoWatchLaterKey = 'download.autoWatchLaterOnDownload';
  static const String autoReactKey = 'download.autoReactOnDownload';
  static const String autoReactEmojiIdsKey = 'download.autoReactEmojiIds';
  static const String triggerKey = 'download.postActionTrigger';
  static const String applyOnSaveWhileReadingKey =
      'download.postActionIncludeAutoSave';

  final int maxConcurrent;
  final int backgroundMaxRetries;
  final bool silentBackground;
  final bool autoBookmark;
  final bool autoKeep;
  final bool autoWatchLater;
  final bool autoReact;
  final List<String> autoReactEmojiIds;
  final PtiloDownloadPostActionTrigger trigger;
  final bool applyOnSaveWhileReading;

  int get effectiveMaxConcurrent => maxConcurrent.clamp(1, 8);
  int get effectiveMaxRetries => backgroundMaxRetries.clamp(0, 5);

  bool get hasAnyPostAction =>
      autoBookmark ||
      autoKeep ||
      autoWatchLater ||
      (autoReact && autoReactEmojiIds.isNotEmpty);

  static List<String> decodeEmojiIds(String raw) {
    final trimmed = raw.trim();
    if (trimmed.isEmpty) return const [];
    try {
      final decoded = jsonDecode(trimmed);
      if (decoded is List) {
        final seen = <String>{};
        final out = <String>[];
        for (final item in decoded) {
          final id = '$item'.trim();
          if (id.isNotEmpty && seen.add(id)) out.add(id);
        }
        return List<String>.unmodifiable(out);
      }
    } catch (_) {
      final seen = <String>{};
      final out = <String>[];
      for (final part in trimmed.split(',')) {
        final id = part.trim();
        if (id.isNotEmpty && seen.add(id)) out.add(id);
      }
      return List<String>.unmodifiable(out);
    }
    return const [];
  }

  static String encodeEmojiIds(Iterable<String> ids) {
    final seen = <String>{};
    final out = <String>[];
    for (final raw in ids) {
      final id = raw.trim();
      if (id.isNotEmpty && seen.add(id)) out.add(id);
    }
    return jsonEncode(out);
  }

  factory PtiloDownloadAutomationConfig.fromSettingsStore(
    PtiloSettingsStore store,
  ) {
    return PtiloDownloadAutomationConfig(
      maxConcurrent: store.intValue(maxConcurrentKey, 3).clamp(1, 8),
      backgroundMaxRetries: store
          .intValue(backgroundMaxRetriesKey, 2)
          .clamp(0, 5),
      silentBackground: store.boolValue(silentBackgroundKey, false),
      autoBookmark: store.boolValue(autoBookmarkKey, false),
      autoKeep: store.boolValue(autoKeepKey, false),
      autoWatchLater: store.boolValue(autoWatchLaterKey, false),
      autoReact: store.boolValue(autoReactKey, false),
      autoReactEmojiIds: decodeEmojiIds(
        store.stringValue(autoReactEmojiIdsKey, ''),
      ),
      trigger: PtiloDownloadPostActionTrigger.fromStorage(
        store.stringValue(triggerKey, 'on_complete'),
      ),
      applyOnSaveWhileReading: store.boolValue(
        applyOnSaveWhileReadingKey,
        false,
      ),
    );
  }

  PtiloDownloadAutomationConfig copyWith({
    int? maxConcurrent,
    int? backgroundMaxRetries,
    bool? silentBackground,
    bool? autoBookmark,
    bool? autoKeep,
    bool? autoWatchLater,
    bool? autoReact,
    List<String>? autoReactEmojiIds,
    PtiloDownloadPostActionTrigger? trigger,
    bool? applyOnSaveWhileReading,
  }) {
    return PtiloDownloadAutomationConfig(
      maxConcurrent: maxConcurrent ?? this.maxConcurrent,
      backgroundMaxRetries: backgroundMaxRetries ?? this.backgroundMaxRetries,
      silentBackground: silentBackground ?? this.silentBackground,
      autoBookmark: autoBookmark ?? this.autoBookmark,
      autoKeep: autoKeep ?? this.autoKeep,
      autoWatchLater: autoWatchLater ?? this.autoWatchLater,
      autoReact: autoReact ?? this.autoReact,
      autoReactEmojiIds: autoReactEmojiIds ?? this.autoReactEmojiIds,
      trigger: trigger ?? this.trigger,
      applyOnSaveWhileReading:
          applyOnSaveWhileReading ?? this.applyOnSaveWhileReading,
    );
  }

  @override
  bool operator ==(Object other) {
    if (identical(this, other)) return true;
    if (other is! PtiloDownloadAutomationConfig) return false;
    if (maxConcurrent != other.maxConcurrent ||
        backgroundMaxRetries != other.backgroundMaxRetries ||
        silentBackground != other.silentBackground ||
        autoBookmark != other.autoBookmark ||
        autoKeep != other.autoKeep ||
        autoWatchLater != other.autoWatchLater ||
        autoReact != other.autoReact ||
        trigger != other.trigger ||
        applyOnSaveWhileReading != other.applyOnSaveWhileReading ||
        autoReactEmojiIds.length != other.autoReactEmojiIds.length) {
      return false;
    }
    for (var i = 0; i < autoReactEmojiIds.length; i++) {
      if (autoReactEmojiIds[i] != other.autoReactEmojiIds[i]) return false;
    }
    return true;
  }

  @override
  int get hashCode => Object.hash(
    maxConcurrent,
    backgroundMaxRetries,
    silentBackground,
    autoBookmark,
    autoKeep,
    autoWatchLater,
    autoReact,
    Object.hashAll(autoReactEmojiIds),
    trigger,
    applyOnSaveWhileReading,
  );
}
