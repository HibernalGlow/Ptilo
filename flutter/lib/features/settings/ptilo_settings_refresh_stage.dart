import 'dart:async';

import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 下拉刷新动效样式实时预览与切换工坊（支持 6 种模式：跟随主题 / 形态轮盘 / 能量流光 /
/// 多边形轨道 / 波浪脉冲 / 极简胶囊），切换即实时写入 `appearance.refreshStyle` 并同步到全局
/// `VenireRefreshStyleScope`。
class PtiloRefreshStyleStage extends StatefulWidget {
  const PtiloRefreshStyleStage({super.key, required this.settingsStore});

  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloRefreshStyleStage> createState() => _PtiloRefreshStyleStageState();
}

class _PtiloRefreshStyleStageState extends State<PtiloRefreshStyleStage> {
  static const _specs =
      <
        ({
          VenireRefreshStyle style,
          String zh,
          String en,
          String descZh,
          String descEn,
          IconData icon,
        })
      >[
        (
          style: VenireRefreshStyle.auto,
          zh: '跟随主题',
          en: 'Auto',
          descZh: 'Expressive 主题自动用形态轮盘，切到 EnergyUI 主题自动切换能量流光',
          descEn: 'Uses Expressive Morph under M3E and switches to EnergyUI Halo under EnergyUI',
          icon: Icons.auto_mode_rounded,
        ),
        (
          style: VenireRefreshStyle.expressiveMorph,
          zh: '形态轮盘',
          en: 'Expressive Morph',
          descZh: 'M3E 官方多边形形变 + 容器胶囊，触发后切换 M3ELoadingIndicator 连续轮转',
          descEn: 'M3E polygon morphing capsule transitioning into contained M3ELoadingIndicator',
          icon: Icons.interests_rounded,
        ),
        (
          style: VenireRefreshStyle.energyHalo,
          zh: '能量流光',
          en: 'EnergyUI Halo',
          descZh: '纯中性灰度胶囊 + 四色羽化光晕与锋利前缘光弧 + 完成后 480ms 内退散归零',
          descEn: 'Muted grayscale capsule with 4-color feathered halo, sharp arc & 480ms recede',
          icon: Icons.flare_rounded,
        ),
        (
          style: VenireRefreshStyle.polygonOrbit,
          zh: '多边形轨道',
          en: 'Polygon Orbit',
          descZh: '四叶草 / 宝石 / 柔星 / 饼干四枚异形随下拉弹性展开并环绕旋转',
          descEn: 'Four expressive polygons orbiting elastically around a superellipse core',
          icon: Icons.hub_rounded,
        ),
        (
          style: VenireRefreshStyle.wavyPulse,
          zh: '波浪脉冲',
          en: 'Wavy Pulse',
          descZh: 'M3E 律动波纹弧线 + 居中图标随阶段弹性形变',
          descEn: 'M3E rhythmic wavy ring with a centered spring-morphing icon',
          icon: Icons.waves_rounded,
        ),
        (
          style: VenireRefreshStyle.minimalPill,
          zh: '极简胶囊',
          en: 'Minimal Pill',
          descZh: '轻量化超椭圆状态胶囊 + 微型 M3E 指示器，兼顾低动效与清爽视图',
          descEn: 'Lightweight superellipse pill with compact M3E indicator for calm views',
          icon: Icons.horizontal_rule_rounded,
        ),
      ];

  double _previewPull = 0.85;
  VenireRefreshVisualPhase _previewPhase = VenireRefreshVisualPhase.refreshing;
  Timer? _demoTimer;

  @override
  void dispose() {
    _demoTimer?.cancel();
    super.dispose();
  }

  void _runCycleDemo() {
    _demoTimer?.cancel();
    setState(() {
      _previewPull = 0.55;
      _previewPhase = VenireRefreshVisualPhase.dragging;
    });
    _demoTimer = Timer(const Duration(milliseconds: 420), () {
      if (!mounted) return;
      setState(() {
        _previewPull = 1.05;
        _previewPhase = VenireRefreshVisualPhase.armed;
      });
      _demoTimer = Timer(const Duration(milliseconds: 420), () {
        if (!mounted) return;
        setState(() {
          _previewPull = 1.0;
          _previewPhase = VenireRefreshVisualPhase.refreshing;
        });
        _demoTimer = Timer(const Duration(milliseconds: 1200), () {
          if (!mounted) return;
          setState(() {
            _previewPull = 1.0;
            _previewPhase = VenireRefreshVisualPhase.completed;
          });
        });
      });
    });
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final shell = VenireShellScope.maybeOf(context);
    final selectedStyle = VenireRefreshStyle.parse(
      widget.settingsStore.stringValue('appearance.refreshStyle', ''),
      fallback: shell?.refreshStyle ?? VenireRefreshStyle.auto,
    );
    final resolvedStyle = selectedStyle.resolve(context);
    final activeSpec = _specs.firstWhere(
      (s) => s.style == selectedStyle,
      orElse: () => _specs.first,
    );

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireStageStatusChip(
              label: ptiloL10n(context, activeSpec.zh, activeSpec.en),
              icon: activeSpec.icon,
              emphasized: true,
            ),
            if (selectedStyle == VenireRefreshStyle.auto)
              VenireStageStatusChip(
                label: ptiloL10n(
                  context,
                  '当前解析：${resolvedStyle == VenireRefreshStyle.energyHalo ? '能量流光' : '形态轮盘'}',
                  'Resolved: ${resolvedStyle == VenireRefreshStyle.energyHalo ? 'EnergyUI Halo' : 'Expressive Morph'}',
                ),
                icon: Icons.palette_outlined,
              ),
          ],
        ),
        const SizedBox(height: 12),
        Container(
          width: double.infinity,
          height: 92,
          decoration: ShapeDecoration(
            color: scheme.surfaceContainerLowest,
            shape: VenireShapes.cardShape,
          ),
          alignment: Alignment.center,
          child: VenireRefreshIndicatorVisual(
            style: selectedStyle,
            progress: _previewPull,
            phase: _previewPhase,
            size: 46,
          ),
        ),
        const SizedBox(height: 8),
        Text(
          ptiloL10n(context, activeSpec.descZh, activeSpec.descEn),
          style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
        ),
      ],
    );

    final controls = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            for (final spec in _specs)
              VenireAnimatedPill(
                key: ValueKey('appearance_refresh_style_${spec.style.name}'),
                label: ptiloL10n(context, spec.zh, spec.en),
                icon: spec.icon,
                selected: selectedStyle == spec.style,
                onTap: () => widget.settingsStore.updateAppearance(
                  shell: shell,
                  refreshStyle: spec.style,
                ),
              ),
          ],
        ),
        const SizedBox(height: 10),
        PtiloConnectedPillGroup<VenireRefreshVisualPhase>(
          keyPrefix: 'refresh_preview_phase',
          selectedValue: _previewPhase,
          onSelected: (phase) {
            _demoTimer?.cancel();
            setState(() {
              _previewPhase = phase;
              if (phase == VenireRefreshVisualPhase.armed ||
                  phase == VenireRefreshVisualPhase.refreshing ||
                  phase == VenireRefreshVisualPhase.completed) {
                _previewPull = 1.0;
              }
            });
          },
          options: [
            (
              value: VenireRefreshVisualPhase.dragging,
              label: ptiloL10n(context, '下拉', 'Drag'),
              icon: null,
            ),
            (
              value: VenireRefreshVisualPhase.armed,
              label: ptiloL10n(context, '就绪', 'Armed'),
              icon: null,
            ),
            (
              value: VenireRefreshVisualPhase.refreshing,
              label: ptiloL10n(context, '刷新中', 'Refreshing'),
              icon: null,
            ),
            (
              value: VenireRefreshVisualPhase.completed,
              label: ptiloL10n(context, '完成', 'Done'),
              icon: null,
            ),
          ],
        ),
        if (_previewPhase == VenireRefreshVisualPhase.dragging) ...[
          const SizedBox(height: 6),
          PtiloLabeledSliderRow(
            label: ptiloL10n(context, '模拟下拉进度', 'Simulated Pull'),
            valueText: '${(_previewPull * 100).round()}%',
            value: _previewPull.clamp(0.1, 1.2),
            min: 0.1,
            max: 1.2,
            divisions: 11,
            onChanged: (v) => setState(() => _previewPull = v),
          ),
        ],
      ],
    );

    return VenirePreviewStage(
      key: const ValueKey('refresh_style_stage'),
      title: ptiloL10n(
        context,
        '下拉刷新动效样式（Expressive / EnergyUI）',
        'Pull-to-Refresh Style (Expressive / EnergyUI)',
      ),
      subtitle: ptiloL10n(
        context,
        '全局持久化生效，支持跟随主题自动切换或手动指定 5 种表现力样式',
        'Persisted globally; auto-follows theme pack or pick any of 5 expressive styles',
      ),
      icon: Icons.refresh_rounded,
      stage: stage,
      controls: controls,
      stageMinHeight: 112,
      actions: [
        FilledButton.tonalIcon(
          key: const ValueKey('refresh_style_demo_btn'),
          onPressed: _runCycleDemo,
          icon: const GlyphIcon(AppGlyphs.play, fill: 1.0, size: 16),
          label: Text(
            ptiloL10n(context, '播放完整刷新周期', 'Play Full Refresh Cycle'),
          ),
        ),
      ],
    );
  }
}
