import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

/// 主题与色彩实时预览舞台：
/// 直接复用真实作品卡片 [PtiloRealArtworkPreviewCard] 与真实 Expressive/EnergyUI 控件，
/// 实时反馈设计风格、明暗、对比度、动态色板预设与 AMOLED 纯黑背景。
class PtiloThemeLiveStage extends StatefulWidget {
  const PtiloThemeLiveStage({
    super.key,
    required this.settingsStore,
  });

  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloThemeLiveStage> createState() => _PtiloThemeLiveStageState();
}

class _PtiloThemeLiveStageState extends State<PtiloThemeLiveStage> {
  PtiloSettingsStore get _store => widget.settingsStore;

  void _onChanged() {
    if (mounted) setState(() {});
  }

  @override
  void initState() {
    super.initState();
    _store.addListener(_onChanged);
  }

  @override
  void didUpdateWidget(PtiloThemeLiveStage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!identical(oldWidget.settingsStore, widget.settingsStore)) {
      oldWidget.settingsStore.removeListener(_onChanged);
      widget.settingsStore.addListener(_onChanged);
    }
  }

  @override
  void dispose() {
    _store.removeListener(_onChanged);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final shell = VenireShellScope.maybeOf(context);
    final isDark =
        shell?.isDarkMode ??
        resolveVenireThemeMode(
              _store.stringValue('ui.theme', ''),
              fallback: Theme.of(context).brightness == Brightness.dark
                  ? ThemeMode.dark
                  : ThemeMode.light,
            ) ==
            ThemeMode.dark;
    final amoled =
        shell?.amoledBlack ?? _store.boolValue('appearance.blackTheme', false);
    final contrast = _store.stringValue(
      'appearance.themeContrastLevel',
      'standard',
    );
    final activePresetId = _store.stringValue(
      'appearance.activeThemePresetId',
      'ptilo_sage',
    );
    final activePreset =
        shell?.preset ?? resolveVenirePalettePreset(activePresetId);
    final activeThemePackId =
        shell?.themePackId ??
        resolveVenireThemePackId(
          _store.stringValue('appearance.themePackId', ''),
          preset: activePreset,
        );
    final isEnergy = activeThemePackId == EnergyThemePack.packId;

    Widget swatchDot(Color color) => Container(
      width: 14,
      height: 14,
      decoration: BoxDecoration(
        color: color,
        shape: BoxShape.circle,
        border: Border.all(
          color: scheme.outlineVariant.withValues(alpha: 0.45),
        ),
      ),
    );

    final stageCanvas = Container(
      padding: const EdgeInsets.all(10),
      decoration: ShapeDecoration(
        color: amoled && isDark ? Colors.black : scheme.surfaceContainerLow,
        shape: RoundedSuperellipseBorder(
          borderRadius: BorderRadius.circular(22),
          side: BorderSide(
            color: contrast == 'high'
                ? scheme.outline
                : scheme.outlineVariant.withValues(alpha: 0.45),
            width: contrast == 'high' ? 1.4 : 1.0,
          ),
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        mainAxisSize: MainAxisSize.min,
        children: [
          Row(
            children: [
              VenirePreviewTarget(
                id: 'brightness',
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(
                      isDark
                          ? Icons.dark_mode_rounded
                          : Icons.light_mode_rounded,
                      size: 13,
                      color: scheme.primary,
                    ),
                    const SizedBox(width: 4),
                    Text(
                      isDark
                          ? ptiloL10n(context, '深色模式', 'Dark')
                          : ptiloL10n(context, '浅色模式', 'Light'),
                      style: tt.labelSmall?.copyWith(
                        fontWeight: FontWeight.w800,
                        color: scheme.onSurface,
                      ),
                    ),
                  ],
                ),
              ),
              const Spacer(),
              VenirePreviewTarget(
                id: 'amoled',
                child: Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 6,
                    vertical: 2,
                  ),
                  decoration: BoxDecoration(
                    color: amoled ? Colors.black : scheme.surfaceContainerHigh,
                    borderRadius: BorderRadius.circular(999),
                    border: Border.all(
                      color: amoled
                          ? scheme.primary.withValues(alpha: 0.7)
                          : scheme.outlineVariant.withValues(alpha: 0.5),
                    ),
                  ),
                  child: Text(
                    amoled ? '#000000' : 'AMOLED Off',
                    style: tt.labelSmall?.copyWith(
                      fontSize: 9.5,
                      fontWeight: FontWeight.w700,
                      color: amoled ? Colors.white : scheme.onSurfaceVariant,
                    ),
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 8),
          Row(
            crossAxisAlignment: CrossAxisAlignment.center,
            children: [
              VenirePreviewTarget(
                id: 'palette',
                child: SizedBox(
                  width: 128,
                  child: PtiloRealArtworkPreviewCard(
                    store: _store,
                    infoStyle: PtiloCardInfoStyle.overlay,
                    aspectMode: PtiloCardAspectMode.square,
                    artwork: ptiloSamplePreviewArtwork,
                    maxWidth: 128,
                    minWidth: 108,
                    height: 128,
                    centered: false,
                  ),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                flex: 10,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(
                      activePreset.label(VenireUiStringsScope.of(context)),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: tt.titleSmall?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 6),
                    VenirePreviewTarget(
                      id: 'pack',
                      child: Wrap(
                        spacing: 6,
                        runSpacing: 6,
                        crossAxisAlignment: WrapCrossAlignment.center,
                        children: [
                          VenireAnimatedPill(
                            label: t.ptilo.bookmark,
                            selected: true,
                            onTap: () {},
                          ),
                          PtiloMiniBadgePill(
                            text: isEnergy ? 'EnergyUI' : 'M3E',
                            bg: scheme.primaryContainer,
                            fg: scheme.onPrimaryContainer,
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 8),
                    Row(
                      children: [
                        swatchDot(scheme.primary),
                        const SizedBox(width: 5),
                        swatchDot(scheme.secondary),
                        const SizedBox(width: 5),
                        swatchDot(scheme.tertiary),
                        const Spacer(),
                        VenirePreviewTarget(
                          id: 'contrast',
                          child: Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 6,
                              vertical: 2,
                            ),
                            decoration: BoxDecoration(
                              color: scheme.surfaceContainerHighest,
                              borderRadius: BorderRadius.circular(6),
                              border: Border.all(
                                color: contrast == 'high'
                                    ? scheme.onSurface
                                    : scheme.outlineVariant,
                              ),
                            ),
                            child: Text(
                              switch (contrast) {
                                'high' => ptiloL10n(context, '高对比', 'High'),
                                'medium' => ptiloL10n(context, '中对比', 'Med'),
                                _ => ptiloL10n(context, '标准', 'Std'),
                              },
                              style: tt.labelSmall?.copyWith(
                                fontSize: 10,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            ],
          ),
        ],
      ),
    );

    return VenireSettingsLivePreview(
      // 宽屏用彩色引线完整标注，窄屏自动切换为同色编号；真开关与切换项原位直操。
      overflow: VenireLivePreviewOverflow.callout,
      key: const ValueKey('theme_live_preview'),
      strings: VenireLivePreviewStrings(
        show: ptiloL10n(context, '启用', 'Enable'),
        hidden: ptiloL10n(context, '关闭', 'Off'),
        close: ptiloL10n(context, '关闭', 'Close'),
        tapToToggle: ptiloL10n(context, '点击开关', 'Tap to toggle'),
        tapToCycleHoldDetails: ptiloL10n(
          context,
          '点击切换 · 长按查看说明',
          'Tap to cycle · Hold for details',
        ),
      ),
      items: [
        VenireLivePreviewItem(
          id: 'pack',
          label: ptiloL10n(context, '界面设计风格', 'UI Design Language'),
          importance: 3,
          bentoWeight: 1.85,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 8,
              runSpacing: 6,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                PtiloConnectedPillGroup<String>(
                  expand: false,
                  selectedValue: activeThemePackId,
                  onSelected: (packId) => unawaited(
                    _store.updateAppearance(shell: shell, themePackId: packId),
                  ),
                  options: const [
                    (
                      value: ExpressiveThemePack.packId,
                      label: 'M3 Expressive',
                      icon: null,
                    ),
                    (
                      value: EnergyThemePack.packId,
                      label: 'EnergyUI',
                      icon: null,
                    ),
                  ],
                ),
                FilledButton.tonalIcon(
                  key: const ValueKey('ptilo_settings_open_energy_playground'),
                  style: FilledButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 6,
                    ),
                  ),
                  onPressed: () {
                    Navigator.of(editorCtx).push(
                      MaterialPageRoute<void>(
                        builder: (_) => Builder(
                          builder: (innerCtx) {
                            final curDark =
                                Theme.of(innerCtx).brightness ==
                                Brightness.dark;
                            final liveEnergy =
                                Theme.of(innerCtx)
                                    .extension<VenireEnergyTheme>() !=
                                null;
                            return VenireEnergyPlaygroundView(
                              brightness: curDark
                                  ? Brightness.dark
                                  : Brightness.light,
                              isEnergyStyle: liveEnergy || isEnergy,
                              onToggleBrightness: shell == null
                                  ? null
                                  : () => unawaited(
                                      _store.updateAppearance(
                                        shell: shell,
                                        mode: shell.isDarkMode
                                            ? ThemeMode.light
                                            : ThemeMode.dark,
                                      ),
                                    ),
                              onToggleThemeStyle: shell == null
                                  ? null
                                  : () => unawaited(
                                      _store.updateAppearance(
                                        shell: shell,
                                        themePackId:
                                            shell.themePackId ==
                                                EnergyThemePack.packId
                                            ? ExpressiveThemePack.packId
                                            : EnergyThemePack.packId,
                                      ),
                                    ),
                            );
                          },
                        ),
                      ),
                    );
                  },
                  icon: const GlyphIcon(AppGlyphs.science, size: 15),
                  label: Text(
                    ptiloL10n(context, 'EnergyUI 实验台', 'Energy Playground'),
                  ),
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'brightness',
          label: ptiloL10n(context, '明暗模式与纯黑背景', 'Brightness & AMOLED'),
          importance: 3,
          bentoWeight: 1.55,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                PtiloExpressiveToggleChip(
                  key: const ValueKey('ptilo_settings_dark_mode'),
                  label: t.ptilo.dark_mode,
                  icon: isDark
                      ? Icons.dark_mode_rounded
                      : Icons.light_mode_rounded,
                  selected: isDark,
                  accentColor: scheme.primary,
                  onTap: () => unawaited(
                    _store.updateAppearance(
                      shell: shell,
                      mode: isDark ? ThemeMode.light : ThemeMode.dark,
                    ),
                  ),
                ),
                PtiloExpressiveToggleChip(
                  label: t.ptilo.amoled_pure_black_background,
                  icon: Icons.contrast_outlined,
                  selected: amoled,
                  accentColor: scheme.secondary,
                  onTap: () => unawaited(
                    _store.updateAppearance(shell: shell, amoledBlack: !amoled),
                  ),
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'palette',
          label: ptiloL10n(context, '动态色板预设', 'Color Palette Preset'),
          importance: 3,
          bentoWeight: 2.2,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                for (final preset in VenirePalettePreset.values)
                  PtiloExpressiveToggleChip(
                    key: ValueKey('ptilo_settings_preset_${preset.name}'),
                    label: preset.label(VenireUiStringsScope.of(editorCtx)),
                    selected: activePreset == preset,
                    accentColor: preset.seedColor,
                    leading: Container(
                      width: 11,
                      height: 11,
                      decoration: BoxDecoration(
                        color: preset.seedColor,
                        shape: BoxShape.circle,
                        border: Border.all(
                          color: scheme.onSurface.withValues(alpha: 0.22),
                          width: 0.8,
                        ),
                      ),
                    ),
                    onTap: () => unawaited(
                      _store.updateAppearance(
                        shell: shell,
                        preset: preset,
                        presetId: preset.name,
                        themePackId: preset == VenirePalettePreset.energy
                            ? EnergyThemePack.packId
                            : null,
                      ),
                    ),
                  ),
                FilledButton.tonalIcon(
                  key: const ValueKey('ptilo_theme_save_preset_btn'),
                  style: FilledButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 6,
                    ),
                  ),
                  onPressed: () async {
                    final ok = await _store.updateAppearance(
                      preset: activePreset,
                      themePackId: activeThemePackId,
                      mode: isDark ? ThemeMode.dark : ThemeMode.light,
                      amoledBlack: amoled,
                    );
                    if (editorCtx.mounted) {
                      final strings = ptiloSettingTranslations(editorCtx);
                      VenireToast.show(
                        editorCtx,
                        ok
                            ? strings.ptilo.current_appearance_saved
                            : strings.ptilo.current_appearance_save_failed,
                        tone: ok ? VenireTone.success : VenireTone.error,
                      );
                    }
                  },
                  icon: const GlyphIcon(AppGlyphs.add, size: 15),
                  label: Text(
                    ptiloL10n(context, '保存预设', 'Save Preset'),
                  ),
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'contrast',
          label: ptiloL10n(context, '色彩对比度', 'Color Contrast'),
          importance: 2,
          bentoWeight: 1.5,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: PtiloConnectedPillGroup<String>(
              expand: false,
              selectedValue: contrast,
              onSelected: (v) =>
                  unawaited(_store.setValue('appearance.themeContrastLevel', v)),
              options: [
                (value: 'standard', label: t.ptilo.standard_contrast, icon: null),
                (value: 'medium', label: t.ptilo.medium_contrast, icon: null),
                (value: 'high', label: t.ptilo.high_contrast, icon: null),
              ],
            ),
          ),
        ),
      ],
      stageBuilder: (_) => VenirePreviewStage(
        key: const ValueKey('theme_live_stage'),
        title: ptiloL10n(context, '主题与色板实时舞台', 'Theme & Palette Live Stage'),
        subtitle: ptiloL10n(
          context,
          '点击设计风格、明暗胶囊、色板容器或对比度即可原地切换',
          'Tap design style, brightness, palette swatches or contrast to edit in place',
        ),
        icon: Icons.palette_outlined,
        stage: stageCanvas,
      ),
    );
  }
}
