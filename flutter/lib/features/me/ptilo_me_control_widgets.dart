import 'package:flutter/material.dart' hide WidgetSpan;

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_thumbnail.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_widgets.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 3. 插画卡片小组件（`me_card_style`，2×1 默认，就地切换卡片比例与信息风格）。
class MeCardStyleWidget extends StatelessWidget {
  const MeCardStyleWidget({
    super.key,
    required this.scope,
    required this.controller,
    required this.settingsStore,
    required this.onOpenCardSettings,
    this.editControls,
  });

  final VenireWidgetScope scope;
  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final VoidCallback onOpenCardSettings;
  final Widget? editControls;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final currentAspect = controller.cardAspectMode;
    final currentInfo = controller.cardInfoStyle;
    final resolvedShape =
        VenireExpressiveShapes.resolve(
          scope.shapeToken,
          seedKey: scope.id,
          shuffleSeed: VenireWidgetShapeSeedScope.of(context),
        ) ??
        M3EShapeKind.slanted;

    return PtiloMeWidgetCardShell(
      scope: scope,
      icon: Icons.grid_view_rounded,
      title: t.ptilo.illustration_card,
      subtitle: scope.isCompact
          ? null
          : '${currentAspect.label} · ${currentInfo.label}',
      badgeText: scope.isWide ? currentInfo.label : null,
      accentRole: WidgetAccentRole.secondary,
      iconShape: resolvedShape,
      onCardTap: scope.isCompact ? onOpenCardSettings : null,
      onOpenFullView: scope.isCompact ? null : onOpenCardSettings,
      editControls: editControls,
      child: Column(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          if (scope.isAmbient)
            Row(
              children: [
                M3EShapeContainer(
                  kind: resolvedShape,
                  width: 28,
                  height: 28,
                  color: scheme.secondary,
                  child: GlyphIcon(AppGlyphs.dashboard, fill: 1.0, size: 14, color: scheme.onSecondary),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    '${t.ptilo.illustration_card} · ${currentAspect.label}',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelLarge?.copyWith(
                      fontWeight: FontWeight.w800,
                      color: scheme.onSecondaryContainer,
                    ),
                  ),
                ),
              ],
            ),
          ConnectedButtonGroup.singleSelect<PtiloCardAspectMode>(
            size: ConnectedButtonSize.xs,
            equalWidth: true,
            selected: currentAspect,
            onChanged: (mode) {
              controller.setCardAspectMode(mode);
              settingsStore.setValue('cards.cardAspectMode', mode.name);
            },
            options: [
              for (final mode in PtiloCardAspectMode.values)
                ConnectedButtonOption<PtiloCardAspectMode>(
                  value: mode,
                  label: Text(switch (mode) {
                    PtiloCardAspectMode.masonry => '瀑布流',
                    PtiloCardAspectMode.square => '1:1',
                    PtiloCardAspectMode.portrait => '3:4',
                    PtiloCardAspectMode.landscape => '4:3',
                  }),
                ),
            ],
          ),
          if (scope.isMedium || scope.isExpanded) ...[
            const SizedBox(height: 8),
            ConnectedButtonGroup.singleSelect<PtiloCardInfoStyle>(
              size: ConnectedButtonSize.xs,
              equalWidth: true,
              selected: currentInfo,
              onChanged: (style) {
                controller.setCardInfoStyle(style);
                settingsStore.setValue('cards.cardInfoStyle', style.name);
              },
              options: [
                for (final style in PtiloCardInfoStyle.values)
                  ConnectedButtonOption<PtiloCardInfoStyle>(
                    value: style,
                    label: Text(style.label),
                  ),
              ],
            ),
          ],
        ],
      ),
    );
  }
}

/// 4. 外观与主题小组件（`me_appearance`，2×2 默认，就地切明暗与 6 套色板预设）。
class MeAppearanceWidget extends StatelessWidget {
  const MeAppearanceWidget({
    super.key,
    required this.scope,
    required this.settingsStore,
    required this.onOpenThemeSettings,
    this.editControls,
  });

  final VenireWidgetScope scope;
  final PtiloSettingsStore settingsStore;
  final VoidCallback onOpenThemeSettings;
  final Widget? editControls;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final shell = VenireShellScope.maybeOf(context);
    final isDark =
        shell?.isDarkMode ?? (Theme.of(context).brightness == Brightness.dark);
    final activePreset =
        shell?.preset ??
        resolveVenirePalettePreset(
          settingsStore.stringValue('appearance.activeThemePresetId', ''),
        );
    final amoled =
        shell?.amoledBlack ??
        settingsStore.boolValue('appearance.blackTheme', false);
    final shapeMorph = settingsStore.boolValue(
      'appearance.shapeMorphEnabled',
      true,
    );

    final themePref =
        shell?.themeMode ??
        resolveVenireThemeMode(
          settingsStore.stringValue('ui.theme', ''),
          fallback: ThemeMode.system,
        );
    const presetDots = <Color>[
      Color(0xFF7B61FF),
      Color(0xFFEC7FA9),
      Color(0xFF4F7A5A),
      Color(0xFF2B7CE9),
      Color(0xFFD9822B),
      Color(0xFF6B72E0),
    ];
    final resolvedShape =
        VenireExpressiveShapes.resolve(
          scope.shapeToken,
          seedKey: scope.id,
          shuffleSeed: VenireWidgetShapeSeedScope.of(context),
        ) ??
        M3EShapeKind.puffy;
    return PtiloMeWidgetCardShell(
      scope: scope,
      icon: Icons.palette_rounded,
      title: t.ptilo.appearance_theme,
      subtitle: scope.isCompact
          ? null
          : '${themePref == ThemeMode.system ? t.ptilo.follow_system : (isDark ? t.ptilo.dark : t.ptilo.light)} · ${activePreset.label(VenireUiStringsScope.of(context))}',
      accentRole: WidgetAccentRole.primary,
      iconShape: resolvedShape,
      onCardTap: scope.isCompact ? onOpenThemeSettings : null,
      onOpenFullView: scope.isCompact ? null : onOpenThemeSettings,
      editControls: editControls,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          if (scope.isAmbient && !scope.isCompact) ...[
            Row(
              children: [
                M3EShapeContainer(
                  kind: resolvedShape,
                  width: 28,
                  height: 28,
                  color: scheme.primary,
                  child: GlyphIcon(AppGlyphs.palette, fill: 1.0, size: 14, color: scheme.onPrimary),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    activePreset.label(VenireUiStringsScope.of(context)),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelLarge?.copyWith(
                      fontWeight: FontWeight.w900,
                      color: scheme.onPrimaryContainer,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 6),
          ],
          ConnectedButtonGroup.singleSelect<ThemeMode>(
            size: ConnectedButtonSize.xs,
            equalWidth: true,
            selected: themePref,
            onChanged: (mode) => settingsStore.updateAppearance(
              shell: shell,
              mode: mode,
            ),
            options: [
              ConnectedButtonOption<ThemeMode>(
                value: ThemeMode.system,
                label: Text(t.ptilo.net_mode_auto),
              ),
              ConnectedButtonOption<ThemeMode>(
                value: ThemeMode.light,
                label: Text(t.ptilo.light),
              ),
              ConnectedButtonOption<ThemeMode>(
                value: ThemeMode.dark,
                label: Text(t.ptilo.dark),
              ),
            ],
          ),
          if (!scope.isCompact) ...[
            const SizedBox(height: 6),
            Expanded(
              child: Column(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  for (var row = 0; row < 2; row++) ...[
                    if (row > 0) const SizedBox(height: 5),
                    Row(
                      children: [
                        for (
                          var col = 0;
                          col < 3 &&
                              row * 3 + col < VenirePalettePreset.values.length;
                          col++
                        ) ...[
                          if (col > 0) const SizedBox(width: 5),
                          Expanded(
                            child: Builder(
                              builder: (context) {
                                final idx = row * 3 + col;
                                final preset = VenirePalettePreset.values[idx];
                                return MeSelectablePill(
                                  text: preset.label(VenireUiStringsScope.of(context)),
                                  leadingDotColor:
                                      presetDots[idx % presetDots.length],
                                  selected: activePreset == preset,
                                  onTap: () => settingsStore.updateAppearance(
                                    shell: shell,
                                    preset: preset,
                                  ),
                                );
                              },
                            ),
                          ),
                        ],
                      ],
                    ),
                  ],
                ],
              ),
            ),
          ],
          if (scope.isMedium || scope.isExpanded) ...[
            const SizedBox(height: 6),
            Row(
              children: [
                Expanded(
                  child: MeMiniToggle(
                    label: t.ptilo.amoled_pure_black,
                    checked: amoled,
                    onToggle: (v) => settingsStore.updateAppearance(
                      shell: shell,
                      amoledBlack: v,
                    ),
                  ),
                ),
                const SizedBox(width: 6),
                Expanded(
                  child: MeMiniToggle(
                    label: t.ptilo.m3e_morph,
                    checked: shapeMorph,
                    onToggle: (v) => settingsStore.setValue(
                      'appearance.shapeMorphEnabled',
                      v,
                    ),
                  ),
                ),
              ],
            ),
          ] else
            Align(
              alignment: Alignment.centerRight,
              child: Text(
                t.ptilo.follow_system_colors_in_theme_settings,
                style: Theme.of(context).textTheme.labelSmall
                    ?.copyWith(color: scheme.onSurfaceVariant),
              ),
            ),
        ],
      ),
    );
  }
}

/// 5. Dock 与导航小组件（`me_dock_nav`，2×1 默认，就地切 Venire 侧栏标签策略与展开状态）。
class MeDockNavWidget extends StatelessWidget {
  const MeDockNavWidget({
    super.key,
    required this.scope,
    required this.sidebarExpanded,
    required this.onToggleSidebarExpanded,
    required this.settingsStore,
    required this.onOpenNavSettings,
    this.editControls,
  });

  final VenireWidgetScope scope;
  final bool sidebarExpanded;
  final VoidCallback onToggleSidebarExpanded;
  final PtiloSettingsStore settingsStore;
  final VoidCallback onOpenNavSettings;
  final Widget? editControls;

  static const _labelModes = [
    ('always', '始终显示'),
    ('selected', '仅选中'),
    ('none', '纯图标'),
  ];

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final labelMode = settingsStore.stringValue(
      'navigation.labelDisplayMode',
      'always',
    );
    final resolvedShape =
        VenireExpressiveShapes.resolve(
          scope.shapeToken,
          seedKey: scope.id,
          shuffleSeed: VenireWidgetShapeSeedScope.of(context),
        ) ??
        M3EShapeKind.clamShell;
    return PtiloMeWidgetCardShell(
      scope: scope,
      icon: Icons.view_sidebar_rounded,
      title: t.ptilo.dock_navigation,
      subtitle: scope.isCompact
          ? null
          : 'Venire 侧栏 · ${sidebarExpanded ? '展开标签' : t.ptilo.compact_icons}',
      badgeText: scope.isWide ? (sidebarExpanded ? '展开' : '收起') : null,
      accentRole: WidgetAccentRole.tertiary,
      iconShape: resolvedShape,
      onCardTap: scope.isCompact ? onOpenNavSettings : null,
      onOpenFullView: scope.isCompact ? null : onOpenNavSettings,
      editControls: editControls,
      child: Column(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          if (scope.isAmbient)
            Row(
              children: [
                M3EShapeContainer(
                  kind: resolvedShape,
                  width: 28,
                  height: 28,
                  color: scheme.tertiary,
                  child: GlyphIcon(AppGlyphs.sidebar(0), size: 14, color: scheme.onTertiary),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    '${t.ptilo.dock_navigation} · ${sidebarExpanded ? '展开' : '收起'}',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelLarge?.copyWith(
                      fontWeight: FontWeight.w800,
                      color: scheme.onTertiaryContainer,
                    ),
                  ),
                ),
              ],
            ),
          ConnectedButtonGroup.singleSelect<String>(
            size: ConnectedButtonSize.xs,
            equalWidth: true,
            selected: labelMode,
            onChanged: (next) => settingsStore.setValue(
              'navigation.labelDisplayMode',
              next,
            ),
            options: [
              for (final entry in _labelModes)
                ConnectedButtonOption<String>(
                  value: entry.$1,
                  label: Text(entry.$2),
                ),
            ],
          ),
          if (scope.isMedium || scope.isExpanded) ...[
            const SizedBox(height: 8),
            MeMiniToggle(
              label: t.ptilo.expand_desktop_sidebar_text_labels,
              checked: sidebarExpanded,
              onToggle: (_) {
                onToggleSidebarExpanded();
                settingsStore.setValue(
                  'navigation.sidebarExpanded',
                  !sidebarExpanded,
                );
              },
            ),
          ],
        ],
      ),
    );
  }
}

/// 6. 图床与系统小组件（`me_system_quick`，2×1 默认，1:1 对齐图床镜像 + 直连状态）。
class MeSystemQuickWidget extends StatelessWidget {
  const MeSystemQuickWidget({
    super.key,
    required this.scope,
    required this.controller,
    required this.settingsStore,
    required this.onOpenNetworkSettings,
    this.editControls,
  });

  final VenireWidgetScope scope;
  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final VoidCallback onOpenNetworkSettings;
  final Widget? editControls;

  static final _hostPresets = [
    ('PIXIV', '原生', t.ptilo.official_native_i_pximg_net),
    ('PIXIV_CAT', 'cat', t.ptilo.pixiv_cat_mirror),
    ('PIXIV_RE', 're', t.ptilo.pixiv_re_mirror),
    ('PIXIV_NL', 'nl', t.ptilo.pixiv_nl_mirror),
  ];

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final activeHost = settingsStore.stringValue(
      'network.imageHostMode',
      settingsStore.stringValue('network.image_host_mode', 'PIXIV'),
    );
    final directOn = settingsStore.boolValue(
      'network.directConnect',
      settingsStore.boolValue('network.direct_connect', false),
    );
    final subtitle = _hostPresets
        .firstWhere((e) => e.$1 == activeHost, orElse: () => _hostPresets.first)
        .$3;
    final resolvedShape =
        VenireExpressiveShapes.resolve(
          scope.shapeToken,
          seedKey: scope.id,
          shuffleSeed: VenireWidgetShapeSeedScope.of(context),
        ) ??
        M3EShapeKind.pentagon;
    return PtiloMeWidgetCardShell(
      scope: scope,
      icon: Icons.public_rounded,
      title: t.ptilo.image_host_system,
      subtitle: scope.isCompact ? null : subtitle,
      badgeText: scope.isWide
          ? (directOn ? t.ptilo.enabled : t.ptilo.direct_off)
          : null,
      accentRole: WidgetAccentRole.neutral,
      iconShape: resolvedShape,
      onCardTap: scope.isCompact ? onOpenNetworkSettings : null,
      onOpenFullView: scope.isCompact ? null : onOpenNetworkSettings,
      editControls: editControls,
      child: Column(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          if (scope.isAmbient)
            Row(
              children: [
                M3EShapeContainer(
                  kind: resolvedShape,
                  width: 28,
                  height: 28,
                  color: scheme.onSurfaceVariant,
                  child: GlyphIcon(AppGlyphs.globe, size: 14, color: scheme.surfaceContainerLowest),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    '${t.ptilo.image_host_system} · ${directOn ? t.ptilo.enabled : t.ptilo.direct_off}',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelLarge?.copyWith(
                      fontWeight: FontWeight.w800,
                      color: scheme.onSurface,
                    ),
                  ),
                ),
              ],
            ),
          ConnectedButtonGroup.singleSelect<String>(
            size: ConnectedButtonSize.xs,
            equalWidth: true,
            selected: activeHost,
            onChanged: (next) => settingsStore.setValue(
              'network.imageHostMode',
              next,
            ),
            options: [
              for (final preset in _hostPresets)
                ConnectedButtonOption<String>(
                  value: preset.$1,
                  label: Text(preset.$2),
                ),
            ],
          ),
        ],
      ),
    );
  }
}

/// 1:1 对齐原版 `MotionShowcaseScreen.kt`（`24_motion_showcase.png`）：
/// 6 大动效分类（形变 / 容器 / 手势 / 转场 / 自适应 / 微交互）+ 规范/档位控制条 + 交互演示区。
class PtiloMotionShowcaseView extends StatefulWidget {
  const PtiloMotionShowcaseView({super.key, this.onBack});

  final VoidCallback? onBack;

  @override
  State<PtiloMotionShowcaseView> createState() =>
      _PtiloMotionShowcaseViewState();
}

class _PtiloMotionShowcaseViewState extends State<PtiloMotionShowcaseView> {
  static const _categories = [
    ('形变', Icons.style_rounded),
    ('容器', Icons.grid_view_rounded),
    ('手势', Icons.air_rounded),
    ('转场', Icons.arrow_forward_rounded),
    ('自适应', Icons.brightness_auto_rounded),
    ('微交互', Icons.query_stats_rounded),
  ];

  int _selected = 0;
  bool _expressiveScheme = true;
  String _speed = 'Default';
  bool _pillMorphed = false;

  Duration get _duration => switch (_speed) {
    'Fast' => VenireMotion.fastEffects,
    'Slow' => VenireMotion.sidebarTransition,
    _ => VenireMotion.defaultEffects,
  };

  Curve get _curve => _expressiveScheme
      ? VenireMotion.standardSpatialCurve
      : VenireMotion.fastSpatialCurve;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final width = VenireViewportScope.widthOf(context);
    final isPhone = width < 600;

    return Scaffold(
      key: const ValueKey('ptilo_motion_showcase_page'),
      appBar: AppBar(
        leading: IconButton(
          onPressed: widget.onBack ?? () => Navigator.of(context).maybePop(),
          icon: const GlyphIcon(AppGlyphs.arrowBack),
          tooltip: t.ptilo.back,
        ),
        title: const Text('Expressive Motion Showcase'),
      ),
      body: ListView(
        padding: EdgeInsets.fromLTRB(
          isPhone ? 12 : 20,
          8,
          isPhone ? 12 : 20,
          32,
        ),
        children: [
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: ConnectedButtonGroup.singleSelect<int>(
              size: ConnectedButtonSize.s,
              selected: _selected,
              onChanged: (idx) => setState(() => _selected = idx),
              options: [
                for (var i = 0; i < _categories.length; i++)
                  ConnectedButtonOption<int>(
                    value: i,
                    icon: VenireAutoGlyphIcon.fromIconData(_categories[i].$2),
                    label: isPhone ? null : Text(_categories[i].$1),
                    tooltip: _categories[i].$1,
                  ),
              ],
            ),
          ),
          const SizedBox(height: 12),
          Material(
            color: scheme.surfaceContainerLow,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(18),
            ),
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Row(
                    children: [
                      SizedBox(
                        width: 40,
                        child: Text(
                          '规范',
                          style: textTheme.labelLarge?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ),
                      ConnectedButtonGroup.singleSelect<bool>(
                        size: ConnectedButtonSize.xs,
                        selected: _expressiveScheme,
                        onChanged: (v) =>
                            setState(() => _expressiveScheme = v),
                        options: const [
                          ConnectedButtonOption<bool>(
                            value: true,
                            label: Text('Expressive'),
                          ),
                          ConnectedButtonOption<bool>(
                            value: false,
                            label: Text('Standard'),
                          ),
                        ],
                      ),
                    ],
                  ),
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      SizedBox(
                        width: 40,
                        child: Text(
                          '档位',
                          style: textTheme.labelLarge?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ),
                      ConnectedButtonGroup.singleSelect<String>(
                        size: ConnectedButtonSize.xs,
                        selected: _speed,
                        onChanged: (sp) => setState(() => _speed = sp),
                        options: const [
                          ConnectedButtonOption<String>(
                            value: 'Fast',
                            label: Text('Fast'),
                          ),
                          ConnectedButtonOption<String>(
                            value: 'Default',
                            label: Text('Default'),
                          ),
                          ConnectedButtonOption<String>(
                            value: 'Slow',
                            label: Text('Slow'),
                          ),
                        ],
                      ),
                    ],
                  ),
                  Align(
                    alignment: Alignment.centerRight,
                    child: FilledButton.tonal(
                      onPressed: () =>
                          setState(() => _pillMorphed = !_pillMorphed),
                      style: FilledButton.styleFrom(
                        shape: const StadiumBorder(),
                      ),
                      child: const Text('重播'),
                    ),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 18),
          _buildDemoBody(scheme, textTheme),
        ],
      ),
    );
  }

  Widget _buildDemoBody(ColorScheme scheme, TextTheme textTheme) {
    final title = switch (_selected) {
      0 => '① Shape Morphing · 形状形变',
      1 => '② Container Transform · 容器转场',
      2 => '③ Gesture Motion · 手势驱动',
      3 => '④ Spatial Transition · 空间过渡',
      4 => '⑤ Adaptive Components · 自适应组件',
      _ => '⑥ Micro Interactions · 微交互反馈',
    };
    final desc = switch (_selected) {
      0 => '按下任意图形会从基础形状弹性形变到强调形状；整块区域在圆角矩形与胶囊之间过渡。',
      1 => '共享容器边界在卡片摘要与完整视图间自然展开。',
      2 => '物理阻尼与速度矢量连续响应单手拖拽阈值。',
      3 => '基于空间坐标与层级方向执行 SharedAxis 转场。',
      4 => '根据桌面/平板/手机断点和减少动态偏好自适应切换。',
      _ => '开关、胶囊按钮组与选中状态遵循一致的弹簧时间曲线。',
    };

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(
          title,
          style: textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w700),
        ),
        const SizedBox(height: 6),
        Text(
          desc,
          style: textTheme.bodyMedium?.copyWith(color: scheme.onSurfaceVariant),
        ),
        const SizedBox(height: 22),
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceEvenly,
          children: [
            M3EShapeContainer(
              kind: M3EShapeKind.clover4Leaf,
              width: 88,
              height: 88,
              color: scheme.primaryContainer,
              child: GlyphIcon(AppGlyphs.account, fill: 1.0, size: 32, color: scheme.onPrimaryContainer),
            ),
            M3EShapeContainer(
              kind: M3EShapeKind.cookie7Sided,
              width: 88,
              height: 88,
              color: scheme.primaryContainer,
              child: GlyphIcon(AppGlyphs.bolt, size: 32, color: scheme.onPrimaryContainer),
            ),
            M3EShapeContainer(
              kind: M3EShapeKind.sunny,
              width: 88,
              height: 88,
              color: scheme.primaryContainer,
              child: GlyphIcon(AppGlyphs.heart, fill: 1.0, size: 32, color: scheme.onPrimaryContainer),
            ),
          ],
        ),
        const SizedBox(height: 22),
        AnimatedContainer(
          duration: _duration,
          curve: _curve,
          height: 72,
          decoration: BoxDecoration(
            color: scheme.secondaryContainer,
            borderRadius: BorderRadius.circular(_pillMorphed ? 36 : 16),
          ),
          child: InkWell(
            borderRadius: BorderRadius.circular(_pillMorphed ? 36 : 16),
            onTap: () => setState(() => _pillMorphed = !_pillMorphed),
            child: Center(
              child: Text(
                _pillMorphed ? '胶囊 Pill（点击回到圆角矩形）' : '圆角矩形 Rounded（点击变胶囊）',
                style: textTheme.bodyLarge?.copyWith(
                  color: scheme.onSecondaryContainer,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
          ),
        ),
        const SizedBox(height: 16),
        Row(
          children: [
            Container(
              width: 12,
              height: 12,
              decoration: BoxDecoration(
                color: scheme.primary,
                borderRadius: BorderRadius.circular(3),
              ),
            ),
            const SizedBox(width: 8),
            Expanded(
              child: Text(
                'spatial · $_speed · ${_expressiveScheme ? "弹性形变（press = fastSpatialSpec）" : "标准缓动"}',
                style: textTheme.labelMedium?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ),
          ],
        ),
      ],
    );
  }
}

class PtiloDownloadTaskCard extends StatelessWidget {
  const PtiloDownloadTaskCard({
    super.key,
    required this.task,
    required this.onTogglePause,
    required this.onCancel,
    required this.onRetry,
    this.onOpenDetail,
    this.onOpenPath,
    this.onOpenFile,
    this.onDelete,
    this.onMoreMenu,
    this.client,
  });

  final PtiloDownloadTaskSummary task;
  final PtiloCoreClient? client;
  final VoidCallback onTogglePause;
  final VoidCallback onCancel;
  final VoidCallback onRetry;
  final VoidCallback? onOpenDetail;
  final VoidCallback? onOpenPath;
  final VoidCallback? onOpenFile;
  final VoidCallback? onDelete;
  final void Function(Offset? anchorPosition)? onMoreMenu;

  static String _detectExt(String path) {
    final dot = path.lastIndexOf('.');
    if (dot > 0 && dot < path.length - 1) {
      final ext = path.substring(dot + 1).toUpperCase();
      if (ext.length <= 5 && !ext.contains('/')) return ext;
    }
    return 'IMG';
  }

  static String _formatSize(int bytes) {
    if (bytes <= 0) return '--';
    if (bytes >= 1024 * 1024) {
      return '${(bytes / (1024 * 1024)).toStringAsFixed(1)} MB';
    }
    return '${(bytes / 1024).round()} KB';
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final isFailed = task.status == 'failed' || task.status == 'cancelled';
    final isCompleted = task.status == 'completed';
    final extLabel = _detectExt(task.outputPath);
    final statusText = switch (task.status) {
      'completed' => '已完成',
      'failed' => t.ptilo.failed,
      'cancelled' => '已取消',
      'paused' => '已暂停',
      'queued' => '排队中',
      _ => '下载中',
    };
    final statusBg = isFailed
        ? scheme.errorContainer
        : (isCompleted ? scheme.secondaryContainer : scheme.primaryContainer);
    final statusFg = isFailed
        ? scheme.onErrorContainer
        : (isCompleted
              ? scheme.onSecondaryContainer
              : scheme.onPrimaryContainer);
    final sourceBadge = task.sourceDisplayName.isNotEmpty
        ? task.sourceDisplayName
        : (task.sourceId.isNotEmpty ? task.sourceId : 'Pixiv');
    final idText = task.nativeId.isNotEmpty ? task.nativeId : '${task.workId}';

    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onSecondaryTapUp: onMoreMenu != null
          ? (details) => onMoreMenu!(details.globalPosition)
          : null,
      child: Material(
        color: scheme.surfaceContainerLow,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
        child: InkWell(
          borderRadius: BorderRadius.circular(20),
          onTap: onOpenDetail ?? (isCompleted ? (onOpenFile ?? onOpenPath) : null),
          onLongPress: onMoreMenu != null ? () => onMoreMenu!(null) : null,
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Row(
              children: [
                ClipRRect(
                  borderRadius: BorderRadius.circular(14),
                  child: Container(
                    width: 82,
                    height: 112,
                    color: scheme.surfaceContainerHigh,
                    child: Stack(
                      fit: StackFit.expand,
                      children: [
                        PtiloDownloadThumbnail(
                          task: task,
                          client: client,
                          cacheWidth: 200,
                          placeholder: Center(
                            child: VenireAutoGlyphIcon.fromIconData(
                              isFailed
                                  ? Icons.error_outline_rounded
                                  : (isCompleted
                                        ? Icons.check_circle_outline_rounded
                                        : Icons.download_rounded),
                              size: 26,
                              color: isFailed ? scheme.error : scheme.primary,
                            ),
                          ),
                        ),
                        Positioned(
                          right: 5,
                          bottom: 5,
                          child: Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 6,
                              vertical: 2,
                            ),
                            decoration: BoxDecoration(
                              color: Colors.black.withValues(alpha: 0.65),
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Text(
                              extLabel,
                              style: const TextStyle(
                                color: Colors.white,
                                fontSize: 10,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Row(
                        children: [
                          Expanded(
                            child: Text(
                              task.title.isNotEmpty ? task.title : '#$idText',
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: textTheme.titleSmall?.copyWith(
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ),
                          if (task.isFromRossi || task.tags.isNotEmpty) ...[
                            const SizedBox(width: 6),
                            Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 7,
                                vertical: 2,
                              ),
                              decoration: BoxDecoration(
                                color: scheme.tertiaryContainer,
                                borderRadius: BorderRadius.circular(999),
                              ),
                              child: Text(
                                task.tags.isNotEmpty
                                    ? task.tags.first
                                    : 'Rossi 下载',
                                style: textTheme.labelSmall?.copyWith(
                                  color: scheme.onTertiaryContainer,
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                            ),
                          ],
                          const SizedBox(width: 6),
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 8,
                              vertical: 2,
                            ),
                            decoration: BoxDecoration(
                              color: statusBg,
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Text(
                              statusText,
                              style: textTheme.labelSmall?.copyWith(
                                color: statusFg,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ),
                        ],
                      ),
                      Text(
                        '$sourceBadge · #$idText · ${_formatSize(task.totalBytes)}',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: textTheme.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                      Text(
                        isFailed && (task.errorMessage?.isNotEmpty ?? false)
                            ? task.errorMessage!
                            : (task.outputPath.isEmpty
                                  ? 'ID $idText'
                                  : task.outputPath),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: textTheme.labelSmall?.copyWith(
                          color: isFailed && (task.errorMessage?.isNotEmpty ?? false)
                              ? scheme.error
                              : scheme.onSurfaceVariant,
                        ),
                      ),
                      if (!isCompleted && !isFailed)
                        ClipRRect(
                          borderRadius: BorderRadius.circular(999),
                          child: M3EProgressIndicator.linear(value: task.progress),
                        ),
                      Row(
                        mainAxisAlignment: MainAxisAlignment.end,
                        children: [
                          if (!isCompleted && !isFailed) ...[
                            OutlinedButton(
                              onPressed: onTogglePause,
                              style: OutlinedButton.styleFrom(
                                visualDensity: VisualDensity.compact,
                                shape: const StadiumBorder(),
                                minimumSize: const Size(0, 28),
                              ),
                              child: Text(task.status == 'paused' ? '继续' : '暂停'),
                            ),
                            const SizedBox(width: 6),
                            FilledButton.tonal(
                              onPressed: onCancel,
                              style: FilledButton.styleFrom(
                                visualDensity: VisualDensity.compact,
                                backgroundColor: scheme.errorContainer,
                                foregroundColor: scheme.onErrorContainer,
                                shape: const StadiumBorder(),
                                minimumSize: const Size(0, 28),
                              ),
                              child: Text(t.ptilo.cancel),
                            ),
                          ] else if (isFailed) ...[
                            if (onDelete != null)
                              IconButton(
                                onPressed: onDelete,
                                tooltip: '移除记录',
                                visualDensity: VisualDensity.compact,
                                iconSize: 16,
                                icon: const GlyphIcon(AppGlyphs.delete),
                              ),
                            FilledButton.tonalIcon(
                              onPressed: onRetry,
                              style: FilledButton.styleFrom(
                                visualDensity: VisualDensity.compact,
                                shape: const StadiumBorder(),
                                minimumSize: const Size(0, 28),
                              ),
                              icon: const GlyphIcon(AppGlyphs.reset, size: 14),
                              label: Text(t.ptilo.retry),
                            ),
                          ] else ...[
                            if (onOpenFile != null)
                              FilledButton.tonalIcon(
                                key: ValueKey('download_open_file_${task.taskId}'),
                                onPressed: onOpenFile,
                                style: FilledButton.styleFrom(
                                  visualDensity: VisualDensity.compact,
                                  shape: const StadiumBorder(),
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 10,
                                  ),
                                  minimumSize: const Size(0, 28),
                                ),
                                icon: const GlyphIcon(
                                  AppGlyphs.openExternal,
                                  size: 14,
                                ),
                                label: const Text('系统打开'),
                              ),
                            if (onOpenPath != null) ...[
                              const SizedBox(width: 4),
                              IconButton.filledTonal(
                                key: ValueKey('download_open_dir_${task.taskId}'),
                                onPressed: onOpenPath,
                                tooltip: '打开所在目录',
                                visualDensity: VisualDensity.compact,
                                constraints: const BoxConstraints.tightFor(
                                  width: 28,
                                  height: 28,
                                ),
                                padding: EdgeInsets.zero,
                                iconSize: 15,
                                icon: const GlyphIcon(AppGlyphs.folder, size: 15),
                              ),
                            ],
                          ],
                          if (onMoreMenu != null) ...[
                            const SizedBox(width: 2),
                            IconButton(
                              key: ValueKey('download_more_${task.taskId}'),
                              onPressed: () => onMoreMenu!(null),
                              tooltip: '更多操作',
                              visualDensity: VisualDensity.compact,
                              constraints: const BoxConstraints.tightFor(
                                width: 28,
                                height: 28,
                              ),
                              padding: EdgeInsets.zero,
                              iconSize: 16,
                              icon: const VenireAutoGlyphIcon.fromIconData(
                                Icons.more_vert_rounded,
                                size: 17,
                              ),
                            ),
                          ],
                        ],
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
