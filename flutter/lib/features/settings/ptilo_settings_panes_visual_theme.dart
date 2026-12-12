part of 'ptilo_settings_panes_visual.dart';

extension _PtiloVisualSettingsThemeAppearancePanes
    on _PtiloVisualSettingsDetailPaneState {
  static const _themePresetSpecs = [
    (
      id: 'energy',
      nameZh: 'Venire 能量',
      nameEn: 'Venire Energy',
      styleZh: '极简灰度 · EnergyUI',
      color: VenireEnergyTokens.blueBase,
      preset: VenirePalettePreset.energy,
      dark: true,
    ),
    (
      id: 'ptilo_sage',
      nameZh: '白面鸮 · 苔青',
      nameEn: 'Ptilo Sage',
      styleZh: '标准 TonalSpot',
      color: Color(0xFF5D7A44),
      preset: VenirePalettePreset.ptiloSage,
      dark: false,
    ),
    (
      id: 'lavender',
      nameZh: '薰衣草紫',
      nameEn: 'Lavender',
      styleZh: '标准 TonalSpot',
      color: Color(0xFF6B5B95),
      preset: VenirePalettePreset.indigoNight,
      dark: false,
    ),
    (
      id: 'sakura',
      nameZh: '樱花粉',
      nameEn: 'Sakura Pink',
      styleZh: '表现力 Expressive',
      color: Color(0xFFD65A7A),
      preset: VenirePalettePreset.sakuraClay,
      dark: false,
    ),
    (
      id: 'matcha',
      nameZh: '抹茶青',
      nameEn: 'Matcha',
      styleZh: '高饱和 Vibrant',
      color: Color(0xFF2E7D32),
      preset: VenirePalettePreset.emeraldMist,
      dark: false,
    ),
    (
      id: 'sky',
      nameZh: '晴空蓝',
      nameEn: 'Sky Blue',
      styleZh: '忠实原色 Fidelity',
      color: Color(0xFF1976D2),
      preset: VenirePalettePreset.fuyunjian,
      dark: false,
    ),
    (
      id: 'amber',
      nameZh: '琥珀暖金',
      nameEn: 'Amber Gold',
      styleZh: '表现力 Expressive',
      color: Color(0xFFBF6D18),
      preset: VenirePalettePreset.rossiCrimson,
      dark: false,
    ),
    (
      id: 'midnight',
      nameZh: '午夜纯黑',
      nameEn: 'Midnight Black',
      styleZh: '高饱和 · OLED',
      color: Color(0xFF673AB7),
      preset: VenirePalettePreset.indigoNight,
      dark: true,
    ),
    (
      id: 'graphite',
      nameZh: '极简石墨',
      nameEn: 'Graphite',
      styleZh: '极简单色',
      color: Color(0xFF455A64),
      preset: VenirePalettePreset.fuyunjian,
      dark: false,
    ),
  ];

  List<Widget> _buildThemePane(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final shell = VenireShellScope.maybeOf(context);
    final isDark =
        shell?.isDarkMode ?? (Theme.of(context).brightness == Brightness.dark);
    final amoled =
        shell?.amoledBlack ??
        settingsStore.boolValue('appearance.blackTheme', false);
    final contrast = settingsStore.stringValue(
      'appearance.themeContrastLevel',
      'standard',
    );
    final activePresetId = settingsStore.stringValue(
      'appearance.activeThemePresetId',
      'ptilo_sage',
    );
    final activeThemePackId =
        shell?.themePackId ??
        resolveVenireThemePackId(
          settingsStore.stringValue('appearance.themePackId', ''),
          preset: resolveVenirePalettePreset(activePresetId),
        );
    final isEnergyStyle = activeThemePackId == EnergyThemePack.packId;
    final paletteStyle = settingsStore.stringValue(
      'appearance.themePaletteStyle',
      'TonalSpot',
    );

    return [
      VenireSettingsWideSlot(
        child: PtiloThemeLiveStage(settingsStore: settingsStore),
      ),
      // 0: 实时主题预览大卡（1:1 对齐 baseline_29）
      KeyedSubtree(
        key: _jumpKeys[0],
        child: M3ECard(
          variant: M3ECardVariant.filled,
          color: ptiloSettingsCardBackground(scheme),
          borderRadius: BorderRadius.circular(24),
          elevation: 0,
          padding: const EdgeInsets.all(16),
          child: Material(
            type: MaterialType.transparency,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    const PtiloBrandLogo(size: 24),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Text(
                        ptiloL10n(context, '实时主题预览', 'Live Theme Preview'),
                        style: tt.labelLarge?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 10,
                        vertical: 4,
                      ),
                      decoration: BoxDecoration(
                        color: scheme.surfaceContainerHigh,
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Text(
                        isEnergyStyle
                            ? 'EnergyUI · ${ptiloL10n(context, '极简灰度', 'Muted Gray')}'
                            : 'M3 Expressive · $paletteStyle',
                        style: tt.labelSmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                SizedBox(
                  height: 92,
                  child: Row(
                    children: [
                      Expanded(
                        flex: 12,
                        child: Container(
                          padding: const EdgeInsets.all(12),
                          decoration: BoxDecoration(
                            color: scheme.primaryContainer,
                            borderRadius: BorderRadius.circular(18),
                          ),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            mainAxisAlignment: MainAxisAlignment.spaceBetween,
                            children: [
                              Row(
                                children: [
                                  Container(
                                    width: 10,
                                    height: 10,
                                    decoration: BoxDecoration(
                                      color: scheme.primary,
                                      shape: BoxShape.circle,
                                    ),
                                  ),
                                  const SizedBox(width: 6),
                                  Expanded(
                                    child: Text(
                                      ptiloL10n(context, '画廊主容器', 'Gallery Surface'),
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                      style: tt.labelMedium?.copyWith(
                                        color: scheme.onPrimaryContainer,
                                        fontWeight: FontWeight.w800,
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                              Wrap(
                                spacing: 6,
                                runSpacing: 4,
                                children: [
                                  Container(
                                    padding: const EdgeInsets.symmetric(
                                      horizontal: 8,
                                      vertical: 3,
                                    ),
                                    decoration: BoxDecoration(
                                      color: scheme.primary,
                                      borderRadius: BorderRadius.circular(999),
                                    ),
                                    child: Text(
                                      ptiloL10n(context, '推荐', 'Recommend'),
                                      style: tt.labelSmall?.copyWith(
                                        color: scheme.onPrimary,
                                        fontSize: 10,
                                        fontWeight: FontWeight.w700,
                                      ),
                                    ),
                                  ),
                                  Container(
                                    padding: const EdgeInsets.symmetric(
                                      horizontal: 8,
                                      vertical: 3,
                                    ),
                                    decoration: BoxDecoration(
                                      color: scheme.surface,
                                      borderRadius: BorderRadius.circular(999),
                                    ),
                                    child: Text(
                                      t.ptilo.bookmark,
                                      style: tt.labelSmall?.copyWith(
                                        color: scheme.onSurface,
                                        fontSize: 10,
                                        fontWeight: FontWeight.w700,
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                            ],
                          ),
                        ),
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        flex: 8,
                        child: Column(
                          children: [
                            Expanded(
                              child: Container(
                                width: double.infinity,
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 10,
                                ),
                                decoration: BoxDecoration(
                                  color: scheme.secondaryContainer,
                                  borderRadius: BorderRadius.circular(14),
                                ),
                                child: Row(
                                  children: [
                                    Container(
                                      width: 8,
                                      height: 8,
                                      decoration: BoxDecoration(
                                        color: scheme.secondary,
                                        shape: BoxShape.circle,
                                      ),
                                    ),
                                    const SizedBox(width: 6),
                                    Expanded(
                                      child: Text(
                                        ptiloL10n(context, '次级胶囊', 'Secondary Pill'),
                                        maxLines: 1,
                                        overflow: TextOverflow.ellipsis,
                                        style: tt.labelMedium?.copyWith(
                                          color: scheme.onSecondaryContainer,
                                          fontWeight: FontWeight.w700,
                                        ),
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                            ),
                            const SizedBox(height: 6),
                            Expanded(
                              child: Container(
                                width: double.infinity,
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 10,
                                ),
                                decoration: BoxDecoration(
                                  color: scheme.tertiaryContainer,
                                  borderRadius: BorderRadius.circular(14),
                                ),
                                child: Row(
                                  children: [
                                    Container(
                                      width: 8,
                                      height: 8,
                                      decoration: BoxDecoration(
                                        color: scheme.tertiary,
                                        shape: BoxShape.circle,
                                      ),
                                    ),
                                    const SizedBox(width: 6),
                                    Expanded(
                                      child: Text(
                                        ptiloL10n(context, '点缀徽标', 'Accent Badge'),
                                        maxLines: 1,
                                        overflow: TextOverflow.ellipsis,
                                        style: tt.labelMedium?.copyWith(
                                          color: scheme.onTertiaryContainer,
                                          fontWeight: FontWeight.w700,
                                        ),
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 10),
                Wrap(
                  spacing: 8,
                  runSpacing: 6,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    FilledButton(
                      onPressed: () {},
                      style: FilledButton.styleFrom(
                        minimumSize: const Size(0, 34),
                        padding: const EdgeInsets.symmetric(horizontal: 14),
                      ),
                      child: Text(ptiloL10n(context, '主按钮', 'Primary')),
                    ),
                    FilledButton.tonal(
                      onPressed: () {},
                      style: FilledButton.styleFrom(
                        minimumSize: const Size(0, 34),
                        padding: const EdgeInsets.symmetric(horizontal: 14),
                      ),
                      child: Text(ptiloL10n(context, '次级按钮', 'Secondary')),
                    ),
                    Text(
                      isDark
                          ? ptiloSettingTranslations(context).ptilo.dark_mode
                          : ptiloL10n(context, '浅色模式', 'Light Mode'),
                      style: tt.labelSmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
      ),

      // 0.5: 界面设计风格引擎切换（直接复用 venire_design_system 共享组件，Ptilo / Rossi 统一）
      VenireThemeStyleSwitcherCard.standard(
        activeThemePackId: activeThemePackId,
        title: ptiloL10n(
          context,
          '界面设计风格（Expressive / EnergyUI）',
          'UI Design Language (Expressive / EnergyUI)',
        ),
        subtitle: ptiloL10n(
          context,
          '独立于色彩预设：可随时在原版 Material 3 Expressive 与 Venire EnergyUI 之间无缝切换',
          'Independent of color presets: switch freely between Material 3 Expressive and Venire EnergyUI',
        ),
        expressiveDescription: ptiloL10n(
          context,
          '当前：Material 3 Expressive（原版表现力色板、超椭圆形状与物理弹簧动效）',
          'Active: Material 3 Expressive (Original expressive tonal palettes, superellipse shapes & spring motion)',
        ),
        energyDescription: ptiloL10n(
          context,
          '当前：Venire EnergyUI（纯中性灰度基底 + 官方四色多色能量导航 + 1+1=3 图标）',
          'Active: Venire EnergyUI (Muted grayscale + 4-color Energy navigation + 1+1=3 icons)',
        ),
        playgroundButtonKey: const ValueKey(
          'ptilo_settings_open_energy_playground',
        ),
        playgroundButtonLabel: ptiloL10n(
          context,
          '打开内置 EnergyUI 光学实验台 (Playground)',
          'Open Built-in EnergyUI Playground',
        ),
        onSelected: (packId) => settingsStore.updateAppearance(
          shell: shell,
          themePackId: packId,
        ),
        onToggleBrightnessInPlayground: shell == null
            ? null
            : () {
                final curDark = shell.isDarkMode;
                settingsStore.updateAppearance(
                  shell: shell,
                  mode: curDark ? ThemeMode.light : ThemeMode.dark,
                );
              },
        onToggleStyleInPlayground: shell == null
            ? null
            : () {
                final curEnergy =
                    shell.themePackId == EnergyThemePack.packId;
                settingsStore.updateAppearance(
                  shell: shell,
                  themePackId: curEnergy
                      ? ExpressiveThemePack.packId
                      : EnergyThemePack.packId,
                );
              },
      ),

      // 0.6: Dock 形态快捷卡（与导航页同源同步）
      _buildThemeDockShortcutCard(context),

      // 1: 主题预设（切换 / 修改）
      KeyedSubtree(
        key: _jumpKeys[1],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(
            context,
            '主题预设（切换 / 修改）',
            'Theme Presets (Switch / Edit)',
          ),
          trailing: FilledButton.tonalIcon(
            key: const ValueKey('ptilo_theme_save_preset_btn'),
            onPressed: () async {
              final savedPreset = resolveVenirePalettePreset(activePresetId);
              final preset = shell?.preset ?? savedPreset;
              final ok = await settingsStore.updateAppearance(
                preset: preset,
                presetId:
                    _themePresetSpecs.any(
                      (spec) =>
                          spec.id == activePresetId && spec.preset == preset,
                    )
                    ? activePresetId
                    : null,
                themePackId: activeThemePackId,
                mode:
                    shell?.themeMode ??
                    resolveVenireThemeMode(
                      settingsStore.stringValue('ui.theme', ''),
                      fallback: isDark ? ThemeMode.dark : ThemeMode.light,
                    ),
                amoledBlack: amoled,
              );
              if (context.mounted) {
                final t = ptiloSettingTranslations(context);
                VenireToast.show(
                  context,
                  ok
                      ? t.ptilo.current_appearance_saved
                      : t.ptilo.current_appearance_save_failed,
                  tone: ok ? VenireTone.success : VenireTone.error,
                );
              }
            },
            icon: const GlyphIcon(AppGlyphs.add, size: 16),
            label: Text(
              ptiloL10n(context, '保存当前为预设', 'Save as Preset'),
            ),
          ),
        ),
      ),
      M3ECard(
        variant: M3ECardVariant.filled,
        color: ptiloSettingsCardBackground(scheme),
        borderRadius: BorderRadius.circular(24),
        elevation: 0,
        padding: const EdgeInsets.all(14),
        child: Material(
          type: MaterialType.transparency,
          child: LayoutBuilder(
            builder: (context, constraints) {
              final cols = constraints.maxWidth < 380 ? 2 : 3;
              final tileWidth = (constraints.maxWidth - (cols - 1) * 8) / cols;
              return Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  for (final spec in _themePresetSpecs)
                    SizedBox(
                      width: tileWidth,
                      child: _ThemePresetChipCard(
                        key: ValueKey(
                          'ptilo_settings_preset_${spec.preset.name}_${spec.id}',
                        ),
                        name: ptiloL10n(context, spec.nameZh, spec.nameEn),
                        subtitle: spec.styleZh,
                        swatch: spec.color,
                        selected: activePresetId == spec.id,
                        onTap: () => settingsStore.updateAppearance(
                          shell: shell,
                          preset: spec.preset,
                          presetId: spec.id,
                          themePackId: spec.id == 'energy'
                              ? EnergyThemePack.packId
                              : null,
                          mode: spec.dark ? ThemeMode.dark : ThemeMode.light,
                          amoledBlack: spec.dark,
                        ),
                      ),
                    ),
                ],
              );
            },
          ),
        ),
      ),

      // 2: 明暗与基础色彩
      KeyedSubtree(
        key: _jumpKeys[2],
        child: PtiloSettingsSectionHeading(
          title: t.ptilo.light_dark_mode_theme_palette_presets,
          subtitle: t
              .ptilo
              .system_colors_apply_across_venire_moss_green_is_used_when_color_extraction_is_unsupported,
        ),
      ),
      Column(
        children: [
          PtiloSegmentedSwitchTile(
            tileKey: const ValueKey('ptilo_settings_dark_mode'),
            index: 0,
            count: 2,
            icon: Icons.dark_mode_rounded,
            title: t.ptilo.dark_mode,
            subtitle: isDark ? t.ptilo.current_dark : t.ptilo.current_light,
            value: isDark,
            onChanged: (v) => settingsStore.updateAppearance(
              shell: shell,
              mode: v ? ThemeMode.dark : ThemeMode.light,
            ),
          ),
          PtiloSegmentedSwitchTile(
            index: 1,
            count: 2,
            icon: Icons.contrast_rounded,
            title: t.ptilo.amoled_pure_black_background,
            subtitle: t.ptilo.enable_pure_black_base_surfaces_in_dark_mode,
            value: amoled,
            onChanged: (v) =>
                settingsStore.updateAppearance(shell: shell, amoledBlack: v),
          ),
        ],
      ),

      // 3: 对比度 & Venire 色板直选
      KeyedSubtree(
        key: _jumpKeys[3],
        child: PtiloSettingsGroupCard(
          title: ptiloL10n(context, '色彩对比度与动态色板', 'Contrast & Dynamic Palette'),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              PtiloConnectedPillGroup<String>(
                keyPrefix: 'theme_contrast',
                selectedValue: contrast,
                onSelected: (v) =>
                    settingsStore.setValue('appearance.themeContrastLevel', v),
                options: [
                  (
                    value: 'standard',
                    label: t.ptilo.standard_contrast,
                    icon: null,
                  ),
                  (value: 'medium', label: t.ptilo.medium_contrast, icon: null),
                  (value: 'high', label: t.ptilo.high_contrast, icon: null),
                ],
              ),
              const SizedBox(height: 10),
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  for (final preset in VenirePalettePreset.values)
                    VenireAnimatedPill(
                      key: ValueKey('ptilo_settings_preset_${preset.name}'),
                      label: preset.label(VenireUiStringsScope.of(context)),
                      selected:
                          (shell?.preset ??
                              resolveVenirePalettePreset(activePresetId)) ==
                          preset,
                      onTap: () => settingsStore.updateAppearance(
                        shell: shell,
                        preset: preset,
                      ),
                    ),
                ],
              ),
            ],
          ),
        ),
      ),
    ];
  }
}

class _ThemePresetChipCard extends StatelessWidget {
  const _ThemePresetChipCard({
    super.key,
    required this.name,
    required this.subtitle,
    required this.swatch,
    required this.selected,
    required this.onTap,
  });

  final String name;
  final String subtitle;
  final Color swatch;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return M3ECard(
      variant: M3ECardVariant.filled,
      color: selected ? scheme.primaryContainer : scheme.surfaceContainerHigh,
      borderRadius: BorderRadius.circular(16),
      border: selected ? BorderSide(color: scheme.primary, width: 1.5) : null,
      elevation: 0,
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
      onPressed: onTap,
      child: Material(
        type: MaterialType.transparency,
        child: Row(
          children: [
            Container(
              width: 22,
              height: 22,
              decoration: BoxDecoration(color: swatch, shape: BoxShape.circle),
            ),
            const SizedBox(width: 8),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(
                    name,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: tt.labelMedium?.copyWith(
                      fontWeight: FontWeight.w700,
                      color: selected
                          ? scheme.onPrimaryContainer
                          : scheme.onSurface,
                    ),
                  ),
                  Text(
                    subtitle,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: tt.labelSmall?.copyWith(
                      fontSize: 10,
                      color: selected
                          ? scheme.onPrimaryContainer.withValues(alpha: 0.78)
                          : scheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
