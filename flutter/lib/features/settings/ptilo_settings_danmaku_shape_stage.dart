import 'package:flutter/material.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/detail/ptilo_danmaku_overlay.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_dialogs.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 弹幕工坊实时预览与调试舞台（替代原 `danmaku.*` 30 个残留 Kotlin 原始字段）：
/// - 在迷你作品画布上实时渲染 `PtiloDanmakuOverlay` 与显示安全区边界；
/// - 支持 3 种弹幕样式、5 种显示区域（含自定义上下边界）、字号/透明度/速度/上限、配色模式与过滤开关；
/// - 内置「发射测试弹幕」「注入垃圾评论测试」与「点击弹幕调试」实时反馈。
class PtiloDanmakuStudioStage extends StatefulWidget {
  const PtiloDanmakuStudioStage({
    super.key,
    required this.controller,
    required this.settingsStore,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloDanmakuStudioStage> createState() =>
      _PtiloDanmakuStudioStageState();
}

class _PtiloDanmakuStudioStageState extends State<PtiloDanmakuStudioStage> {
  final List<({String text, DanmakuSource source})> _samples = [
    (text: '光影层次太细腻了！', source: DanmakuSource.comments),
    (text: '#白面鸮', source: DanmakuSource.tags),
    (text: '同画师新作：晨雾庭院', source: DanmakuSource.artistWorks),
    (text: '相关推荐：星轨与风车', source: DanmakuSource.recommendations),
    (text: '构图神仙级别', source: DanmakuSource.comments),
  ];
  int _emitCounter = 0;
  String? _lastDebugEvent;

  PtiloSettingsStore get _store => widget.settingsStore;

  void _emitSample() {
    _emitCounter++;
    setState(() {
      _samples.insert(0, (
        text: ptiloL10n(
          context,
          '测试弹幕 #$_emitCounter · 实时生效',
          'Test Danmaku #$_emitCounter · Live',
        ),
        source: DanmakuSource.comments,
      ));
      _lastDebugEvent = ptiloL10n(
        context,
        '已发射测试弹幕 #$_emitCounter',
        'Emitted test danmaku #$_emitCounter',
      );
    });
  }

  void _injectSpamAndEmpty() {
    setState(() {
      _samples.insert(0, (text: '   ', source: DanmakuSource.comments));
      _samples.insert(0, (text: '!!!!!!!', source: DanmakuSource.comments));
      _samples.insert(0, (
        text: '加微刷赞 https://spam.invalid',
        source: DanmakuSource.comments,
      ));
      _lastDebugEvent = ptiloL10n(
        context,
        '已注入 3 条空/垃圾评论，观察过滤计数器变化',
        'Injected 3 empty/spam comments; check filter counter',
      );
    });
  }

  void _resetDefaults() {
    _store.setValues({
      'danmaku.enabled': true,
      'danmaku.showInDetail': true,
      'danmaku.showInViewer': false,
      'danmaku.allowInteraction': true,
      'danmaku.loopPlayback': true,
      'danmaku.displayArea': 'EDGE_BANDS',
      'danmaku.customAreaStart': 0.08,
      'danmaku.customAreaEnd': 0.64,
      'danmaku.stylePreset': 'TRANSLUCENT_PILL',
      'danmaku.colorMode': 'SOURCE_ACCENT',
      'danmaku.fontScale': 1.0,
      'danmaku.globalAlpha': 0.88,
      'danmaku.globalSpeed': 1.0,
      'danmaku.maxOnScreen': 18,
      'danmaku.filterSpamComments': true,
      'danmaku.filterEmptyComments': true,
      'danmaku.autoTranslateComments': true,
    });
    setState(() {
      _lastDebugEvent = ptiloL10n(
        context,
        '已恢复弹幕默认参数',
        'Restored default danmaku parameters',
      );
    });
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final cfg = PtiloDanmakuConfig.fromStore(_store);
    final enabledSources = widget.controller.danmakuSources.isEmpty
        ? {DanmakuSource.comments, DanmakuSource.tags}
        : widget.controller.danmakuSources;
    final rendered = cfg.enabled
        ? cfg.filterItems(_samples, enabledSources)
        : const <({String text, DanmakuSource source})>[];
    final intercepted =
        _samples.where((e) => enabledSources.contains(e.source)).length -
        rendered.length;
    final bands = cfg.resolvedVerticalBands();

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireStageStatusChip(
              label: cfg.enabled
                  ? ptiloL10n(
                      context,
                      '渲染 ${rendered.length} 条',
                      'Rendered ${rendered.length}',
                    )
                  : ptiloL10n(context, '弹幕已关闭', 'Danmaku Off'),
              icon: Icons.subtitles_rounded,
              emphasized: cfg.enabled,
            ),
            VenireStageStatusChip(
              label: ptiloL10n(
                context,
                '已拦截 $intercepted 条',
                'Blocked $intercepted',
              ),
              icon: Icons.shield_outlined,
            ),
            VenireStageStatusChip(
              label: '${(cfg.globalAlpha * 100).round()}% · ${cfg.globalSpeed.toStringAsFixed(1)}×',
              icon: Icons.speed_rounded,
            ),
          ],
        ),
        const SizedBox(height: 10),
        SizedBox(
          height: 156,
          width: double.infinity,
          child: ClipRRect(
            borderRadius: BorderRadius.circular(18),
            child: Stack(
              fit: StackFit.expand,
              children: [
                const VenireStageArtworkTile(seed: 2, radius: 18),
                // 可视化显示区域安全带边界
                for (final band in bands)
                  Positioned.fill(
                    child: FractionallySizedBox(
                      alignment: Alignment(
                        0,
                        (band.$1 + band.$2) - 1.0,
                      ),
                      heightFactor: (band.$2 - band.$1).clamp(0.1, 1.0),
                      child: Container(
                        decoration: BoxDecoration(
                          color: scheme.primary.withValues(alpha: 0.14),
                          border: Border.symmetric(
                            horizontal: BorderSide(
                              color: scheme.primary.withValues(alpha: 0.55),
                              width: 1,
                            ),
                          ),
                        ),
                      ),
                    ),
                  ),
                Align(
                  alignment: Alignment(
                    0,
                    bands.isEmpty ? -1.0 : (bands.first.$1 * 2 - 1.0),
                  ),
                  child: PtiloDanmakuOverlay(
                    items: _samples,
                    enabledSources: enabledSources,
                    config: cfg,
                    maxLanes: 3,
                    onTapItem: (item) => setState(() {
                      _lastDebugEvent = ptiloL10n(
                        context,
                        '交互命中：${item.text}',
                        'Tapped: ${item.text}',
                      );
                    }),
                  ),
                ),
              ],
            ),
          ),
        ),
        if (_lastDebugEvent != null) ...[
          const SizedBox(height: 8),
          Text(
            _lastDebugEvent!,
            key: const ValueKey('danmaku_stage_debug_status'),
            style: tt.labelSmall?.copyWith(
              color: scheme.primary,
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ],
    );

    final controls = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        PtiloSegmentedSwitchTile(
          tileKey: const ValueKey('danmaku_master_enabled'),
          index: 0,
          count: 5,
          icon: Icons.subtitles_rounded,
          title: ptiloL10n(context, '启用弹幕总开关', 'Enable Danmaku'),
          value: cfg.enabled,
          onChanged: (v) => _store.setValue('danmaku.enabled', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 1,
          count: 5,
          icon: Icons.view_sidebar_rounded,
          title: ptiloL10n(context, '作品详情页显示弹幕', 'Show in Artwork Detail'),
          value: cfg.showInDetail,
          onChanged: (v) => _store.setValue('danmaku.showInDetail', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 2,
          count: 5,
          icon: Icons.fullscreen_rounded,
          title: ptiloL10n(context, '大图查看器显示弹幕', 'Show in Fullscreen Viewer'),
          value: cfg.showInViewer,
          onChanged: (v) => _store.setValue('danmaku.showInViewer', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 3,
          count: 5,
          icon: Icons.touch_app_rounded,
          title: ptiloL10n(context, '允许点击弹幕交互', 'Allow Interactive Tap'),
          value: cfg.allowInteraction,
          onChanged: (v) => _store.setValue('danmaku.allowInteraction', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 4,
          count: 5,
          icon: Icons.loop_rounded,
          title: ptiloL10n(context, '循环播放与过滤空/垃圾评论', 'Loop & Filter Empty/Spam'),
          value: cfg.filterSpamComments && cfg.filterEmptyComments,
          onChanged: (v) => _store.setValues({
            'danmaku.filterSpamComments': v,
            'danmaku.filterEmptyComments': v,
            'danmaku.loopPlayback': v,
          }),
        ),
        const SizedBox(height: 12),
        Text(
          ptiloL10n(context, '弹幕样式预设', 'Danmaku Style Preset'),
          style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 6),
        Row(
          children: [
            VenireVisualOptionCard<String>(
              key: const ValueKey('danmaku_style_outlined'),
              value: 'OUTLINED_TEXT',
              selectedValue: cfg.stylePreset,
              label: ptiloL10n(context, '描边纯字', 'Outlined'),
              onSelected: (v) => _store.setValue('danmaku.stylePreset', v),
              preview: (_) => const _DanmakuStylePreview(style: 'OUTLINED_TEXT'),
            ),
            const SizedBox(width: 8),
            VenireVisualOptionCard<String>(
              key: const ValueKey('danmaku_style_pill'),
              value: 'TRANSLUCENT_PILL',
              selectedValue: cfg.stylePreset,
              label: ptiloL10n(context, '半透胶囊', 'Pill'),
              onSelected: (v) => _store.setValue('danmaku.stylePreset', v),
              preview: (_) =>
                  const _DanmakuStylePreview(style: 'TRANSLUCENT_PILL'),
            ),
            const SizedBox(width: 8),
            VenireVisualOptionCard<String>(
              key: const ValueKey('danmaku_style_card'),
              value: 'COMPACT_CARD',
              selectedValue: cfg.stylePreset,
              label: ptiloL10n(context, '图文浮卡', 'Card'),
              onSelected: (v) => _store.setValue('danmaku.stylePreset', v),
              preview: (_) => const _DanmakuStylePreview(style: 'COMPACT_CARD'),
            ),
          ],
        ),
        const SizedBox(height: 12),
        Text(
          ptiloL10n(context, '显示区域与配色模式', 'Display Area & Color Mode'),
          style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 6),
        PtiloConnectedPillGroup<String>(
          keyPrefix: 'danmaku_area',
          expand: false,
          selectedValue: cfg.displayArea,
          onSelected: (v) => _store.setValue('danmaku.displayArea', v),
          options: [
            (
              value: 'TOP_QUARTER',
              label: ptiloL10n(context, '顶部 25%', 'Top 25%'),
              icon: null,
            ),
            (
              value: 'TOP_HALF',
              label: ptiloL10n(context, '上半屏', 'Top Half'),
              icon: null,
            ),
            (
              value: 'EDGE_BANDS',
              label: ptiloL10n(context, '避让中心', 'Edge Bands'),
              icon: null,
            ),
            (
              value: 'FULL',
              label: ptiloL10n(context, '全画幅', 'Full'),
              icon: null,
            ),
            (
              value: 'CUSTOM',
              label: ptiloL10n(context, '自定义', 'Custom'),
              icon: null,
            ),
          ],
        ),
        if (cfg.displayArea == 'CUSTOM') ...[
          const SizedBox(height: 8),
          PtiloLabeledSliderRow(
            label: ptiloL10n(context, '自定义区域顶边', 'Custom Area Top'),
            valueText: '${(cfg.customAreaStart * 100).round()}%',
            value: cfg.customAreaStart,
            min: 0.0,
            max: 0.8,
            divisions: 16,
            onChanged: (v) => _store.setValue('danmaku.customAreaStart', v),
          ),
          PtiloLabeledSliderRow(
            label: ptiloL10n(context, '自定义区域底边', 'Custom Area Bottom'),
            valueText: '${(cfg.customAreaEnd * 100).round()}%',
            value: cfg.customAreaEnd,
            min: 0.2,
            max: 1.0,
            divisions: 16,
            onChanged: (v) => _store.setValue('danmaku.customAreaEnd', v),
          ),
        ],
        const SizedBox(height: 8),
        PtiloConnectedPillGroup<String>(
          keyPrefix: 'danmaku_color_mode',
          selectedValue: cfg.colorMode,
          onSelected: (v) => _store.setValue('danmaku.colorMode', v),
          options: [
            (
              value: 'THEME',
              label: ptiloL10n(context, '跟随主题', 'Theme'),
              icon: null,
            ),
            (
              value: 'SOURCE_ACCENT',
              label: ptiloL10n(context, '按源区分', 'By Source'),
              icon: null,
            ),
            (
              value: 'CUSTOM',
              label: ptiloL10n(context, '强调色', 'Accent'),
              icon: null,
            ),
          ],
        ),
        const SizedBox(height: 10),
        PtiloLabeledSliderRow(
          sliderKey: const ValueKey('danmaku_alpha_slider'),
          label: ptiloL10n(context, '弹幕透明度', 'Danmaku Opacity'),
          valueText: '${(cfg.globalAlpha * 100).round()}%',
          value: cfg.globalAlpha,
          min: 0.25,
          max: 1.0,
          divisions: 15,
          onChanged: (v) => _store.setValue('danmaku.globalAlpha', v),
        ),
        PtiloLabeledSliderRow(
          sliderKey: const ValueKey('danmaku_font_scale_slider'),
          label: ptiloL10n(context, '字体缩放', 'Font Scale'),
          valueText: '${cfg.fontScale.toStringAsFixed(2)}×',
          value: cfg.fontScale,
          min: 0.8,
          max: 1.4,
          divisions: 12,
          onChanged: (v) => _store.setValue('danmaku.fontScale', v),
        ),
        PtiloLabeledSliderRow(
          label: ptiloL10n(context, '弹幕流速与同屏上限', 'Speed & Max On-Screen'),
          valueText: '${cfg.globalSpeed.toStringAsFixed(1)}× · ${cfg.maxOnScreen}',
          value: cfg.maxOnScreen.toDouble(),
          min: 6,
          max: 40,
          divisions: 17,
          onChanged: (v) => _store.setValue('danmaku.maxOnScreen', v.round()),
        ),
      ],
    );

    return VenirePreviewStage(
      key: const ValueKey('danmaku_studio_stage'),
      title: ptiloL10n(context, '弹幕样式、区域与过滤工坊', 'Danmaku Style, Area & Filter Studio'),
      subtitle: ptiloL10n(
        context,
        '完整接管 DanmakuSettings · 实时预览安全区与拦截效果',
        'Full DanmakuSettings UI · live safe-zone & spam filter debugger',
      ),
      icon: Icons.subtitles_rounded,
      stage: stage,
      controls: controls,
      actions: [
        FilledButton.tonalIcon(
          key: const ValueKey('danmaku_studio_open_control_sheet'),
          onPressed: () => showPtiloDanmakuControlSheet(context, widget.controller),
          icon: const GlyphIcon(AppGlyphs.subtitles, size: 15),
          label: Text(ptiloL10n(context, '打开弹幕控制抽屉', 'Danmaku Sheet')),
        ),
        FilledButton.tonalIcon(
          key: const ValueKey('danmaku_stage_emit_btn'),
          onPressed: _emitSample,
          icon: const GlyphIcon(AppGlyphs.send, size: 15),
          label: Text(ptiloL10n(context, '发射测试弹幕', 'Emit Test')),
        ),
        OutlinedButton.icon(
          key: const ValueKey('danmaku_stage_spam_btn'),
          onPressed: _injectSpamAndEmpty,
          icon: const GlyphIcon(AppGlyphs.bug, size: 15),
          label: Text(ptiloL10n(context, '注入垃圾评论', 'Inject Spam')),
        ),
        TextButton.icon(
          onPressed: _resetDefaults,
          icon: const GlyphIcon(AppGlyphs.reset, size: 15),
          label: Text(ptiloL10n(context, '重置', 'Reset')),
        ),
      ],
    );
  }
}

class _DanmakuStylePreview extends StatelessWidget {
  const _DanmakuStylePreview({required this.style});
  final String style;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Center(
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
        decoration: switch (style) {
          'OUTLINED_TEXT' => null,
          'COMPACT_CARD' => BoxDecoration(
            color: scheme.surfaceContainerHighest,
            borderRadius: BorderRadius.circular(6),
            border: Border.all(color: scheme.primary),
          ),
          _ => BoxDecoration(
            color: scheme.inverseSurface.withValues(alpha: 0.72),
            borderRadius: BorderRadius.circular(999),
          ),
        },
        child: Text(
          'Aa',
          style: TextStyle(
            fontSize: 11,
            fontWeight: FontWeight.w800,
            color: style == 'TRANSLUCENT_PILL'
                ? scheme.onInverseSurface
                : scheme.primary,
          ),
        ),
      ),
    );
  }
}

/// Expressive 几何形状变形工坊（替代 `appearance.shape*` 9 个残留 Kotlin 原始字段）：
/// 支持固定 Hero 形状预设、随机触发策略、周期秒数与 5 类 UI 表面作用域开关，
/// 提供实时 `M3EShapeContainer` 预览与一键随机形变调试按钮。
class PtiloExpressiveShapeStage extends StatefulWidget {
  const PtiloExpressiveShapeStage({super.key, required this.settingsStore});

  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloExpressiveShapeStage> createState() =>
      _PtiloExpressiveShapeStageState();
}

class _PtiloExpressiveShapeStageState extends State<PtiloExpressiveShapeStage> {
  static const _shapePresets = <({String id, String zh, String en, M3EShapeKind kind})>[
    (id: 'COOKIE_12_SIDED', zh: '十二瓣饼干', en: '12-Sided', kind: M3EShapeKind.cookie12Sided),
    (id: 'COOKIE_9_SIDED', zh: '九瓣饼干', en: '9-Sided', kind: M3EShapeKind.cookie9Sided),
    (id: 'CLOVER_4_LEAF', zh: '四叶草', en: 'Clover', kind: M3EShapeKind.clover4Leaf),
    (id: 'SUNNY', zh: '暖阳', en: 'Sunny', kind: M3EShapeKind.sunny),
    (id: 'FLOWER', zh: '花簇', en: 'Flower', kind: M3EShapeKind.flower),
    (id: 'SOFT_BURST', zh: '柔星', en: 'Soft Burst', kind: M3EShapeKind.softBurst),
  ];

  int _shuffleIndex = 0;

  PtiloSettingsStore get _store => widget.settingsStore;

  M3EShapeKind _resolveKind(String presetId) {
    for (final p in _shapePresets) {
      if (p.id == presetId) return p.kind;
    }
    return M3EShapeKind.cookie12Sided;
  }

  void _shuffleShape() {
    setState(() => _shuffleIndex = (_shuffleIndex + 1) % _shapePresets.length);
    _store.setValue(
      'appearance.shapeFixedHeroPreset',
      _shapePresets[_shuffleIndex].id,
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final morphEnabled = _store.boolValue('appearance.shapeMorphEnabled', true);
    final trigger = _store.stringValue(
      'appearance.shapeRandomTrigger',
      'ON_LAUNCH',
    );
    final intervalSec = _store.intValue(
      'appearance.shapeRandomIntervalSeconds',
      30,
    );
    final heroPreset = _store.stringValue(
      'appearance.shapeFixedHeroPreset',
      'COOKIE_12_SIDED',
    );
    final applyAvatars = _store.boolValue('appearance.shapeApplyAvatars', true);
    final applyHero = _store.boolValue('appearance.shapeApplyHero', true);
    final applyEmpty = _store.boolValue(
      'appearance.shapeApplyEmptyStates',
      true,
    );
    final applyBadges = _store.boolValue('appearance.shapeApplyBadges', true);
    final applyMedia = _store.boolValue(
      'appearance.shapeApplyMediaAccents',
      true,
    );

    final activeKind = _resolveKind(heroPreset);
    Widget surfacePreview(String label, IconData icon, bool active) {
      final child = VenireAutoGlyphIcon.fromIconData(icon, size: 18, color: active ? scheme.onPrimaryContainer : scheme.onSurfaceVariant);
      return Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          active && morphEnabled
              ? M3EShapeContainer(
                  kind: activeKind,
                  width: 44,
                  height: 44,
                  color: scheme.primaryContainer,
                  child: child,
                )
              : Container(
                  width: 44,
                  height: 44,
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainerHighest,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: child,
                ),
          const SizedBox(height: 4),
          Text(
            label,
            style: tt.labelSmall?.copyWith(
              fontSize: 10,
              color: active ? scheme.primary : scheme.onSurfaceVariant,
              fontWeight: active ? FontWeight.w700 : FontWeight.w500,
            ),
          ),
        ],
      );
    }

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireStageStatusChip(
              label: heroPreset,
              icon: Icons.interests_rounded,
              emphasized: morphEnabled,
            ),
            VenireStageStatusChip(
              label: '$trigger · ${intervalSec}s',
              icon: Icons.schedule_rounded,
            ),
          ],
        ),
        const SizedBox(height: 12),
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceAround,
          children: [
            surfacePreview(
              ptiloL10n(context, '头像', 'Avatar'),
              Icons.person_rounded,
              applyAvatars,
            ),
            surfacePreview(
              ptiloL10n(context, 'Hero', 'Hero'),
              Icons.auto_awesome_rounded,
              applyHero,
            ),
            surfacePreview(
              ptiloL10n(context, '空态', 'Empty'),
              Icons.inbox_rounded,
              applyEmpty,
            ),
            surfacePreview(
              ptiloL10n(context, '徽章', 'Badge'),
              Icons.verified_rounded,
              applyBadges,
            ),
            surfacePreview(
              ptiloL10n(context, '媒体', 'Media'),
              Icons.image_rounded,
              applyMedia,
            ),
          ],
        ),
      ],
    );

    final controls = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          ptiloL10n(context, '随机触发策略与 Hero 形状预设', 'Morph Trigger & Hero Shape'),
          style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 6),
        PtiloConnectedPillGroup<String>(
          keyPrefix: 'shape_trigger',
          selectedValue: trigger,
          onSelected: (v) => _store.setValue('appearance.shapeRandomTrigger', v),
          options: [
            (
              value: 'ON_LAUNCH',
              label: ptiloL10n(context, '启动时随机', 'On Launch'),
              icon: null,
            ),
            (
              value: 'PERIODIC',
              label: ptiloL10n(context, '定时轮换', 'Periodic'),
              icon: null,
            ),
            (
              value: 'FIXED',
              label: ptiloL10n(context, '固定预设', 'Fixed'),
              icon: null,
            ),
          ],
        ),
        if (trigger == 'PERIODIC') ...[
          const SizedBox(height: 8),
          PtiloLabeledSliderRow(
            label: ptiloL10n(context, '形变轮换周期', 'Morph Interval'),
            valueText: '${intervalSec}s',
            value: intervalSec.toDouble(),
            min: 5,
            max: 120,
            divisions: 23,
            onChanged: (v) => _store.setValue(
              'appearance.shapeRandomIntervalSeconds',
              v.round(),
            ),
          ),
        ],
        const SizedBox(height: 8),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            for (final preset in _shapePresets)
              VenireAnimatedPill(
                key: ValueKey('shape_preset_${preset.id}'),
                label: ptiloL10n(context, preset.zh, preset.en),
                selected: heroPreset == preset.id,
                onTap: () =>
                    _store.setValue('appearance.shapeFixedHeroPreset', preset.id),
              ),
          ],
        ),
        const SizedBox(height: 10),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireAnimatedPill(
              key: const ValueKey('shape_apply_avatars'),
              label: ptiloL10n(context, '作用于头像', 'Avatars'),
              selected: applyAvatars,
              onTap: () => _store.setValue(
                'appearance.shapeApplyAvatars',
                !applyAvatars,
              ),
            ),
            VenireAnimatedPill(
              key: const ValueKey('shape_apply_hero'),
              label: ptiloL10n(context, '作用于 Hero', 'Hero'),
              selected: applyHero,
              onTap: () =>
                  _store.setValue('appearance.shapeApplyHero', !applyHero),
            ),
            VenireAnimatedPill(
              key: const ValueKey('shape_apply_empty'),
              label: ptiloL10n(context, '作用于空态', 'Empty States'),
              selected: applyEmpty,
              onTap: () => _store.setValue(
                'appearance.shapeApplyEmptyStates',
                !applyEmpty,
              ),
            ),
            VenireAnimatedPill(
              key: const ValueKey('shape_apply_badges'),
              label: ptiloL10n(context, '作用于徽章', 'Badges'),
              selected: applyBadges,
              onTap: () => _store.setValue(
                'appearance.shapeApplyBadges',
                !applyBadges,
              ),
            ),
            VenireAnimatedPill(
              key: const ValueKey('shape_apply_media'),
              label: ptiloL10n(context, '作用于媒体点缀', 'Media Accents'),
              selected: applyMedia,
              onTap: () => _store.setValue(
                'appearance.shapeApplyMediaAccents',
                !applyMedia,
              ),
            ),
          ],
        ),
      ],
    );

    return VenirePreviewStage(
      key: const ValueKey('expressive_shape_stage'),
      title: ptiloL10n(
        context,
        'Expressive 几何形状作用域与形变工坊',
        'Expressive Shape Targets & Morph Studio',
      ),
      subtitle: ptiloL10n(
        context,
        '实时观察 M3EShapeContainer 在 5 类表面上的应用与形变切换',
        'Live M3EShapeContainer preview across 5 UI surfaces',
      ),
      icon: Icons.interests_rounded,
      stage: stage,
      controls: controls,
      stageMinHeight: 108,
      actions: [
        FilledButton.tonalIcon(
          key: const ValueKey('shape_stage_shuffle_btn'),
          onPressed: _shuffleShape,
          icon: const GlyphIcon(AppGlyphs.shuffle, size: 15),
          label: Text(ptiloL10n(context, '随机形变测试', 'Shuffle Shape')),
        ),
      ],
    );
  }
}
