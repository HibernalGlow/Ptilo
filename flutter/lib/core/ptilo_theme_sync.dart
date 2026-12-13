import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_control_dial.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_creator_index.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 启动时从 Rust SQLite 设置表读取的已保存外观状态。
typedef PtiloSavedAppearance = ({
  VenirePalettePreset preset,
  String themePackId,
  ThemeMode themeMode,
  bool amoledBlack,
  bool useDynamicColor,
  VenireMotionTier motionTier,
  VenireRefreshStyle refreshStyle,
});

const PtiloSavedAppearance defaultPtiloAppearance = (
  preset: VenirePalettePreset.system,
  themePackId: ExpressiveThemePack.packId,
  themeMode: ThemeMode.dark,
  amoledBlack: false,
  useDynamicColor: true,
  motionTier: VenireMotionTier.rich,
  refreshStyle: VenireRefreshStyle.auto,
);

/// 解析持久化的主题风格包 ID（默认 `material_3_expressive`，保留原版 Expressive UI）。
String resolveVenireThemePackId(String? rawId, {VenirePalettePreset? preset}) {
  final normalized = rawId?.trim().toLowerCase() ?? '';
  if (normalized == EnergyThemePack.packId || normalized == 'energy') {
    return EnergyThemePack.packId;
  }
  if (normalized == ExpressiveThemePack.packId || normalized == 'expressive') {
    return ExpressiveThemePack.packId;
  }
  if (preset == VenirePalettePreset.energy) {
    return EnergyThemePack.packId;
  }
  return ExpressiveThemePack.packId;
}

/// 将持久化存储的预设 ID（兼容 `VenirePalettePreset.name` 与主题面板 spec ID）映射为 [VenirePalettePreset]。
VenirePalettePreset resolveVenirePalettePreset(
  String? rawId, {
  VenirePalettePreset fallback = VenirePalettePreset.system,
}) => _readPreset(rawId) ?? fallback;

VenirePalettePreset? _readPreset(String? rawId) {
  final id = rawId?.trim() ?? '';
  if (id.isEmpty) return null;
  for (final preset in VenirePalettePreset.values) {
    if (preset.name.toLowerCase() == id.toLowerCase()) {
      return preset;
    }
  }
  return switch (id.toLowerCase().replaceFirst(RegExp(r'^preset_'), '')) {
    'ptilo_sage' => VenirePalettePreset.ptiloSage,
    'lavender' || 'midnight' || 'amoled' => VenirePalettePreset.indigoNight,
    'sakura' => VenirePalettePreset.sakuraClay,
    'matcha' => VenirePalettePreset.emeraldMist,
    'sky' || 'graphite' || 'monochrome' => VenirePalettePreset.fuyunjian,
    'amber' => VenirePalettePreset.rossiCrimson,
    'energy' || 'venire_energy' => VenirePalettePreset.energy,
    _ => null,
  };
}

/// 将持久化存储的主题模式字符串映射为 [ThemeMode]。
ThemeMode resolveVenireThemeMode(
  String? rawTheme, {
  ThemeMode fallback = ThemeMode.dark,
}) {
  return switch (rawTheme?.trim().toLowerCase()) {
    'light' => ThemeMode.light,
    'dark' => ThemeMode.dark,
    'system' || 'auto' => ThemeMode.system,
    _ => fallback,
  };
}

String serializeVenireThemeMode(ThemeMode mode) => switch (mode) {
  ThemeMode.light => 'light',
  ThemeMode.dark => 'dark',
  ThemeMode.system => 'auto',
};

const _kLocalAppearancePresetKey = 'venire.appearance.activeThemePresetId';
const _kLocalAppearanceThemePackKey = 'venire.appearance.themePackId';
const _kLocalAppearanceThemeModeKey = 'venire.appearance.themeMode';
const _kLocalAppearanceBlackThemeKey = 'venire.appearance.blackTheme';
const _kLocalAppearanceMotionTierKey = 'venire.appearance.motionTier';
const _kLocalAppearanceRefreshStyleKey = 'venire.appearance.refreshStyle';
const _kLocalAppearanceDynamicColorKey = 'venire.appearance.useDynamicColor';

Future<void> _mirrorAppearanceToLocalPrefs({
  String? presetId,
  String? themePackId,
  String? themeMode,
  bool? amoledBlack,
  bool? useDynamicColor,
  String? motionTier,
  String? refreshStyle,
}) async {
  try {
    final prefs = await SharedPreferences.getInstance();
    if (presetId != null && presetId.isNotEmpty) {
      await prefs.setString(_kLocalAppearancePresetKey, presetId);
    }
    if (themePackId != null && themePackId.isNotEmpty) {
      await prefs.setString(_kLocalAppearanceThemePackKey, themePackId);
    }
    if (themeMode != null && themeMode.isNotEmpty) {
      await prefs.setString(_kLocalAppearanceThemeModeKey, themeMode);
    }
    if (amoledBlack != null) {
      await prefs.setBool(_kLocalAppearanceBlackThemeKey, amoledBlack);
    }
    if (useDynamicColor != null) {
      await prefs.setBool(_kLocalAppearanceDynamicColorKey, useDynamicColor);
    }
    if (motionTier != null && motionTier.isNotEmpty) {
      await prefs.setString(_kLocalAppearanceMotionTierKey, motionTier);
    }
    if (refreshStyle != null && refreshStyle.isNotEmpty) {
      await prefs.setString(_kLocalAppearanceRefreshStyleKey, refreshStyle);
    }
  } catch (e) {
    debugPrint('Ptilo local appearance prefs mirror skipped: $e');
  }
}

Future<
  ({
    String? presetId,
    String? themePackId,
    String? themeMode,
    bool? amoledBlack,
    bool? useDynamicColor,
    String? motionTier,
    String? refreshStyle,
  })
>
_readLocalAppearancePrefs() async {
  try {
    final prefs = await SharedPreferences.getInstance();
    return (
      presetId: prefs.getString(_kLocalAppearancePresetKey),
      themePackId: prefs.getString(_kLocalAppearanceThemePackKey),
      themeMode: prefs.getString(_kLocalAppearanceThemeModeKey),
      amoledBlack: prefs.getBool(_kLocalAppearanceBlackThemeKey),
      useDynamicColor: prefs.getBool(_kLocalAppearanceDynamicColorKey),
      motionTier: prefs.getString(_kLocalAppearanceMotionTierKey),
      refreshStyle: prefs.getString(_kLocalAppearanceRefreshStyleKey),
    );
  } catch (_) {
    return (
      presetId: null,
      themePackId: null,
      themeMode: null,
      amoledBlack: null,
      useDynamicColor: null,
      motionTier: null,
      refreshStyle: null,
    );
  }
}

/// 启动 `runApp` 前读取 Rust SQLite + 本地 SharedPreferences 中保存的主题风格包、
/// 色板、明暗模式与纯黑开关，确保切换即自动持久化，冷启动不闪回默认 Expressive。
Future<PtiloSavedAppearance> loadSavedPtiloAppearance({
  required PtiloCoreClient client,
  VenirePalettePreset fallbackPreset = VenirePalettePreset.system,
  ThemeMode fallbackThemeMode = ThemeMode.dark,
}) async {
  final local = await _readLocalAppearancePrefs();
  try {
    await client.connect();
    Future<String?> read(String key) async {
      try {
        final v = await client.getSetting(key);
        return (v != null && v.trim().isNotEmpty) ? v : null;
      } catch (e) {
        debugPrint('Ptilo appearance read failed ($key): $e');
        return null;
      }
    }

    final presetRaw = await read('appearance.activeThemePresetId');
    final packRaw = await read('appearance.themePackId');
    final modeRaw = await read('ui.theme') ?? await read('appearance.appTheme');
    final blackRaw = await read('appearance.blackTheme');
    final dynamicRaw = await read('appearance.useDynamicColor');
    final tierRaw = await read('appearance.motionTier');
    final reducedRaw = await read('appearance.reducedMotion');
    final refreshStyleRaw = await read('appearance.refreshStyle');
    // Rust SQLite (`ptilo_settings_kv`) is the single source of truth.
    Map? appearance;
    if (presetRaw == null ||
        packRaw == null ||
        modeRaw == null ||
        blackRaw == null ||
        refreshStyleRaw == null ||
        (tierRaw == null && reducedRaw == null)) {
      try {
        final snapshot = jsonDecode(await client.exportSettingsJson());
        if (snapshot is Map) {
          final grouped = snapshot['appearance'];
          appearance = grouped is Map ? grouped : null;
        }
      } catch (e) {
        debugPrint('Ptilo appearance export failed: $e');
      }
    }
    String? fromSnapshot(String field) {
      final raw = appearance?[field]?.toString();
      return (raw != null && raw.trim().isNotEmpty) ? raw : null;
    }

    final legacyReduced =
        (reducedRaw ?? fromSnapshot('reducedMotion'))?.trim().toLowerCase() ==
        'true';
    final resolvedPreset = resolveVenirePalettePreset(
      presetRaw ?? fromSnapshot('activeThemePresetId') ?? local.presetId,
      fallback: fallbackPreset,
    );
    final resolvedPackRaw =
        packRaw ?? fromSnapshot('themePackId') ?? local.themePackId;
    final resolvedBlackRaw = blackRaw ?? fromSnapshot('blackTheme');
    final resolvedDynamicRaw = dynamicRaw ?? fromSnapshot('useDynamicColor');
    return (
      preset: resolvedPreset,
      themePackId: resolveVenireThemePackId(
        resolvedPackRaw,
        preset: resolvedPreset,
      ),
      themeMode: resolveVenireThemeMode(
        modeRaw ?? fromSnapshot('appTheme') ?? local.themeMode,
        fallback: fallbackThemeMode,
      ),
      amoledBlack: resolvedBlackRaw != null
          ? resolvedBlackRaw.trim().toLowerCase() == 'true'
          : (local.amoledBlack ?? false),
      useDynamicColor: resolvedDynamicRaw != null
          ? resolvedDynamicRaw.trim().toLowerCase() != 'false'
          : (local.useDynamicColor ?? true),
      motionTier: VenireMotionTier.resolveFromSettings(
        rawTier: tierRaw ?? fromSnapshot('motionTier') ?? local.motionTier,
        legacyReducedMotion: legacyReduced,
      ),
      refreshStyle: VenireRefreshStyle.parse(
        refreshStyleRaw ?? fromSnapshot('refreshStyle') ?? local.refreshStyle,
      ),
    );
  } catch (e) {
    debugPrint('Ptilo appearance load failed: $e');
    final fallbackResolvedPreset = resolveVenirePalettePreset(
      local.presetId,
      fallback: fallbackPreset,
    );
    return (
      preset: fallbackResolvedPreset,
      themePackId: resolveVenireThemePackId(
        local.themePackId,
        preset: fallbackResolvedPreset,
      ),
      themeMode: resolveVenireThemeMode(
        local.themeMode,
        fallback: fallbackThemeMode,
      ),
      amoledBlack: local.amoledBlack ?? false,
      useDynamicColor: local.useDynamicColor ?? true,
      motionTier: VenireMotionTier.resolveFromSettings(
        rawTier: local.motionTier,
        legacyReducedMotion: false,
      ),
      refreshStyle: VenireRefreshStyle.parse(local.refreshStyle),
    );
  }
}

extension PtiloAppearanceSettings on PtiloSettingsStore {
  /// Queue one write for a settings gesture before reflecting it in the shell,
  /// and mirror immediately to SharedPreferences so switching takes effect and
  /// survives restarts without needing an explicit Save tap.
  Future<bool> updateAppearance({
    VenireShellController? shell,
    VenirePalettePreset? preset,
    String? presetId,
    String? themePackId,
    ThemeMode? mode,
    bool? amoledBlack,
    bool? useDynamicColor,
    VenireMotionTier? motionTier,
    VenireRefreshStyle? refreshStyle,
  }) {
    final serialized = mode == null ? null : serializeVenireThemeMode(mode);
    final resolvedPresetId = preset == null ? null : (presetId ?? preset.name);
    unawaited(
      _mirrorAppearanceToLocalPrefs(
        presetId: resolvedPresetId,
        themePackId: themePackId,
        themeMode: serialized,
        amoledBlack: amoledBlack,
        useDynamicColor: useDynamicColor,
        motionTier: motionTier?.name,
        refreshStyle: refreshStyle?.name,
      ),
    );
    final write = setValues({
      if (resolvedPresetId != null)
        'appearance.activeThemePresetId': resolvedPresetId,
      if (themePackId != null) 'appearance.themePackId': themePackId,
      if (serialized != null) ...{
        'ui.theme': serialized,
        'appearance.appTheme': serialized,
      },
      if (amoledBlack != null) 'appearance.blackTheme': amoledBlack,
      if (useDynamicColor != null)
        'appearance.useDynamicColor': useDynamicColor,
      if (motionTier != null) ...{
        'appearance.motionTier': motionTier.name,
        'appearance.reducedMotion': motionTier.isReducedOrOff,
      },
      if (refreshStyle != null) 'appearance.refreshStyle': refreshStyle.name,
    });
    if (preset != null) shell?.setPreset(preset);
    if (themePackId != null) shell?.setThemePackId(themePackId);
    if (mode != null) shell?.setThemeMode(mode);
    if (amoledBlack != null) shell?.setAmoledBlack(amoledBlack);
    if (useDynamicColor != null) shell?.setUseDynamicColor(useDynamicColor);
    if (motionTier != null) shell?.setMotionTier(motionTier);
    if (refreshStyle != null) shell?.setRefreshStyle(refreshStyle);
    return write;
  }

  void persistShellPreset(VenirePalettePreset preset) {
    if (_readPreset(stringValue('appearance.activeThemePresetId', '')) !=
        preset) {
      updateAppearance(preset: preset);
    }
  }

  void persistShellThemePackId(String packId) {
    if (stringValue('appearance.themePackId', '') != packId) {
      updateAppearance(themePackId: packId);
    }
  }

  void persistShellThemeMode(ThemeMode mode) {
    final serialized = serializeVenireThemeMode(mode);
    if (stringValue('ui.theme', '') != serialized) {
      updateAppearance(mode: mode);
    }
  }

  void persistShellAmoledBlack(bool enabled) {
    if (stringValue('appearance.blackTheme', '') != enabled.toString()) {
      updateAppearance(amoledBlack: enabled);
    }
  }

  void persistShellUseDynamicColor(bool enabled) {
    if (stringValue('appearance.useDynamicColor', '') != enabled.toString()) {
      updateAppearance(useDynamicColor: enabled);
    }
  }

  void persistShellMotionTier(VenireMotionTier tier) {
    final current = VenireMotionTier.resolveFromSettings(
      rawTier: stringValue('appearance.motionTier', ''),
      legacyReducedMotion: boolValue('appearance.reducedMotion', false),
    );
    if (current != tier ||
        stringValue('appearance.motionTier', '') != tier.name) {
      updateAppearance(motionTier: tier);
    }
  }

  void persistShellRefreshStyle(VenireRefreshStyle style) {
    final current = VenireRefreshStyle.parse(
      stringValue('appearance.refreshStyle', ''),
    );
    if (current != style ||
        stringValue('appearance.refreshStyle', '') != style.name) {
      updateAppearance(refreshStyle: style);
    }
  }
}

/// The host appearance is loaded before runApp. Workspace hydration only
/// applies workspace preferences and cannot overwrite a newer shell choice.
void applyHydratedSettingsToController({
  required PtiloSettingsStore settingsStore,
  required PtiloWorkspaceController controller,
}) {
  // Pawchive creators imported via the account card join followed artists.
  controller.followedArtistIds.addAll([
    for (final c in ptiloParsePawchiveCreators(
      settingsStore.stringValue('pawchive.favoriteCreators', ''),
    ))
      c.handle,
  ]);
  if (settingsStore.hasKey(kPtiloCollectionFiltersStorageKey)) {
    controller.hydrateCollectionFiltersFromJson(
      settingsStore.stringValue(kPtiloCollectionFiltersStorageKey, ''),
    );
  }
  if (settingsStore.hasKey('cards.cardAspectMode')) {
    final rawAspect = settingsStore
        .stringValue('cards.cardAspectMode', '')
        .toLowerCase();
    for (final mode in PtiloCardAspectMode.values) {
      if (mode.name.toLowerCase() == rawAspect) {
        controller.setCardAspectMode(mode);
        break;
      }
    }
  }
  if (settingsStore.hasKey('cards.cardInfoStyle')) {
    final rawStyle = settingsStore
        .stringValue('cards.cardInfoStyle', '')
        .toLowerCase();
    for (final style in PtiloCardInfoStyle.values) {
      if (style.name.toLowerCase() == rawStyle) {
        controller.setCardInfoStyle(style);
        break;
      }
    }
  }
  if (settingsStore.hasKey('cards.cardDragFollow')) {
    controller.setCardDragFollow(
      settingsStore.boolValue('cards.cardDragFollow', true),
    );
  }
  if (settingsStore.hasKey('danmaku.filterSpamComments') ||
      settingsStore.hasKey('danmaku.spamFilterEnabled')) {
    controller.toggleDanmakuSpamFilter(
      settingsStore.boolValue(
        'danmaku.filterSpamComments',
        settingsStore.boolValue('danmaku.spamFilterEnabled', true),
      ),
    );
  }
  if (settingsStore.hasKey('search.searchSortType')) {
    final rawSort = settingsStore.stringValue('search.searchSortType', '');
    controller.searchSort = switch (rawSort) {
      'POPULAR_DESC' => 'popular_desc',
      'DATE_ASC' => 'date_asc',
      'DATE_DESC' => 'date_desc',
      _ => controller.searchSort,
    };
  }
  if (settingsStore.hasKey('search.aiFilter')) {
    controller.searchHideAi =
        settingsStore.stringValue('search.aiFilter', '') == 'HIDE_AI';
  }
  if (settingsStore.hasKey('search.r18Filter')) {
    controller.searchHideR18 =
        settingsStore.stringValue('search.r18Filter', '') == 'ALL_AGES';
  }
  if (settingsStore.hasKey('search.starIllustMinimum')) {
    final minStars = settingsStore.intValue('search.starIllustMinimum', 0);
    controller.searchMinBookmarks = minStars > 0 ? minStars : null;
  }
  if (settingsStore.hasKey('search.searchSizeFilter')) {
    controller.searchResolutionBucket =
        settingsStore.stringValue('search.searchSizeFilter', 'ALL') == 'LARGE'
        ? '1k_3k'
        : 'all';
  }
  controller.deleteAiIllust = settingsStore.boolValue(
    'browsing.deleteAIIllust',
    false,
  );
  controller.aiBlockStrength = settingsStore.intValue(
    'browsing.aiBlockStrength',
    0,
  );
  controller.aiBlockExemptFollowedAuthors = settingsStore.boolValue(
    'browsing.aiBlockExemptFollowedAuthors',
    true,
  );
  controller.aiTagAssistEnabled = settingsStore.boolValue(
    'browsing.aiTagAssistEnabled',
    true,
  );
  controller.hideBookmarkedInRankings = settingsStore.boolValue(
    'browsing.filterRankBookmarked',
    false,
  );
  controller.hideBookmarkedInRecommend = settingsStore.boolValue(
    'browsing.filterRecmdBookmarked',
    false,
  );
  controller.hideBookmarkedInSearch = settingsStore.boolValue(
    'browsing.searchFilterBookmarked',
    false,
  );
  controller.bookmarkPrivateByDefault = settingsStore.boolValue(
    'bookmark.privateStar',
    settingsStore.boolValue('bookmark.privateByDefault', false),
  );
  controller.bookmarkAllowUnbookmark = settingsStore.boolValue(
    'bookmark.allowUnbookmark',
    true,
  );
  controller.bookmarkAutoFollowAfterStar = settingsStore.boolValue(
    'bookmark.autoFollowAfterStar',
    settingsStore.boolValue('bookmark.followArtistOnBookmark', false),
  );
  controller.bookmarkAutoDownloadAfterStar = settingsStore.boolValue(
    'bookmark.autoDownloadAfterStar',
    false,
  );
  controller.bookmarkShowCardButton = settingsStore.boolValue(
    'bookmark.showIllustCardBookmarkButton',
    true,
  );
  controller.novelFilterMinTextLength = settingsStore.intValue(
    'novelReader.novelFilterMinTextLength',
    0,
  );
  controller.novelFilterMaxTextLength = settingsStore.intValue(
    'novelReader.novelFilterMaxTextLength',
    0,
  );
  controller.novelFilterMaxTagNameLength = settingsStore.intValue(
    'novelReader.novelFilterMaxTagNameLength',
    0,
  );
  controller.downloadDateGroupingMode = settingsStore.stringValue(
    'download.dateGroupingMode',
    'NONE',
  );
  controller.downloadDateGroupingSource = settingsStore.stringValue(
    'download.dateGroupingSource',
    'DOWNLOADED',
  );
  controller.downloadCreateIllustSubfolder = settingsStore.boolValue(
    'download.createIllustSubfolder',
    false,
  );
  controller.downloadR18DivideSave = settingsStore.boolValue(
    'download.r18DivideSave',
    false,
  );
  controller.downloadAiDivideSave = settingsStore.boolValue(
    'download.AIDivideSave',
    false,
  );
  controller.downloadPageIndexFrom1 = settingsStore.boolValue(
    'download.pageIndexFrom1',
    true,
  );
  controller.downloadPadPageNumber = settingsStore.boolValue(
    'download.padPageNumber',
    false,
  );
  controller.setRestoreBubblesOnStartup(
    settingsStore.boolValue('navigation.restoreBubblesOnStartup', true),
  );
  PtiloQuickReviewControlConfigStore.instance.syncFromSettingsStore(
    settingsStore,
  );
  if (settingsStore.hasKey(ptiloCompleteBatchAdvancesKey)) {
    final autoAdv = settingsStore.boolValue(
      ptiloCompleteBatchAdvancesKey,
      false,
    );
    controller.quickReview.setAutoAdvance(autoAdv);
  }
}
