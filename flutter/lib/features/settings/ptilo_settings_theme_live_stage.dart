import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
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

    final stageCanvas = Column(
      crossAxisAlignment: CrossAxisAlignment.center,
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 8,
          alignment: WrapAlignment.center,
          children: [
            VenirePreviewTarget(
              id: 'pack',
              child: VenireStageStatusChip(
                label: isEnergy ? 'EnergyUI' : 'M3 Expressive',
                icon: isEnergy
                    ? Icons.bolt_rounded
                    : Icons.auto_awesome_rounded,
                emphasized: true,
              ),
            ),
            VenirePreviewTarget(
              id: 'brightness',
              child: VenireStageStatusChip(
                label: isDark
                    ? ptiloL10n(context, '深色模式', 'Dark')
                    : ptiloL10n(context, '浅色模式', 'Light'),
                icon: isDark
                    ? Icons.dark_mode_rounded
                    : Icons.light_mode_rounded,
                emphasized: isDark,
              ),
            ),
            VenirePreviewTarget(
              id: 'amoled',
              child: VenireStageStatusChip(
                label: amoled
                    ? ptiloL10n(context, 'AMOLED 纯黑', 'AMOLED On')
                    : ptiloL10n(context, 'AMOLED 关', 'AMOLED Off'),
                icon: Icons.contrast_outlined,
                emphasized: amoled,
              ),
            ),
            VenirePreviewTarget(
              id: 'contrast',
              child: VenireStageStatusChip(
                label: switch (contrast) {
                  'high' => ptiloL10n(context, '高对比度', 'High Contrast'),
                  'medium' => ptiloL10n(context, '中对比度', 'Medium Contrast'),
                  _ => ptiloL10n(context, '标准对比度', 'Standard'),
                },
                icon: Icons.contrast_rounded,
              ),
            ),
          ],
        ),
        const SizedBox(height: 12),
        VenirePreviewTarget(
          id: 'palette',
          child: Container(
            padding: const EdgeInsets.all(14),
            decoration: ShapeDecoration(
              color: amoled && isDark
                  ? Colors.black
                  : scheme.surfaceContainerLow,
              shape: RoundedSuperellipseBorder(
                borderRadius: BorderRadius.circular(22),
                side: BorderSide(
                  color: scheme.outlineVariant.withValues(alpha: 0.45),
                ),
              ),
            ),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.center,
              children: [
                Expanded(
                  flex: 11,
                  child: PtiloRealArtworkPreviewCard(
                    store: _store,
                    infoStyle: PtiloCardInfoStyle.overlay,
                    aspectMode: PtiloCardAspectMode.square,
                    artwork: ptiloSamplePreviewArtwork,
                    maxWidth: 176,
                    minWidth: 124,
                    height: 146,
                    centered: false,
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
                      Wrap(
                        spacing: 6,
                        runSpacing: 6,
                        children: [
                          VenireAnimatedPill(
                            label: t.ptilo.bookmark,
                            selected: true,
                            onTap: () {},
                          ),
                          VenireAnimatedPill(
                            label: ptiloL10n(context, '探索', 'Discover'),
                            selected: false,
                            onTap: () {},
                          ),
                        ],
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
                          IgnorePointer(
                            child: VenireSwitch(value: true, onChanged: (_) {}),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ],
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
          description: ptiloL10n(
            context,
            '单击在 M3 Expressive 与 EnergyUI 间快速切换；控制控件形态、容器层次与高光质感。',
            'Tap to switch between M3 Expressive and EnergyUI, changing component shapes, surfaces, and glow style.',
          ),
          visible: true,
          interaction: VenireLivePreviewInteraction.cycle,
          onCycle: () {
            final next = isEnergy
                ? ExpressiveThemePack.packId
                : EnergyThemePack.packId;
            unawaited(_store.updateAppearance(shell: shell, themePackId: next));
          },
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: PtiloConnectedPillGroup<String>(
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
          ),
        ),
        VenireLivePreviewItem(
          id: 'brightness',
          label: t.ptilo.dark_mode,
          visible: isDark,
          interaction: VenireLivePreviewInteraction.toggle,
          onVisibleChanged: (v) => unawaited(
            _store.updateAppearance(
              shell: shell,
              mode: v ? ThemeMode.dark : ThemeMode.light,
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'palette',
          label: ptiloL10n(context, '动态色板预设', 'Color Palette Preset'),
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                for (final preset in VenirePalettePreset.values)
                  VenireAnimatedPill(
                    label: preset.label(VenireUiStringsScope.of(context)),
                    selected: activePreset == preset,
                    onTap: () => unawaited(
                      _store.updateAppearance(shell: shell, preset: preset),
                    ),
                  ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'contrast',
          label: ptiloL10n(context, '色彩对比度', 'Color Contrast'),
          description: ptiloL10n(
            context,
            '单击在「标准 → 中 → 高」对比度间循环切换，提升文字与控件边缘的可读性。',
            'Tap to cycle Standard → Medium → High contrast for crisper text and control separation.',
          ),
          visible: true,
          interaction: VenireLivePreviewInteraction.cycle,
          onCycle: () {
            final next = switch (contrast) {
              'standard' => 'medium',
              'medium' => 'high',
              _ => 'standard',
            };
            unawaited(_store.setValue('appearance.themeContrastLevel', next));
          },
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
        VenireLivePreviewItem(
          id: 'amoled',
          label: t.ptilo.amoled_pure_black_background,
          visible: amoled,
          interaction: VenireLivePreviewInteraction.toggle,
          onVisibleChanged: (v) => unawaited(
            _store.updateAppearance(shell: shell, amoledBlack: v),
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
