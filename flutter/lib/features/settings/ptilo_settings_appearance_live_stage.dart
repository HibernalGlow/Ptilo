import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/core/ptilo_performance.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/core/ptilo_window_chrome.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_settings_sheet.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_dialogs.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';

/// 外观与详情实时预览舞台：
/// 统一承载语言、动效、详情布局、弹幕过滤、桌面窗口标题栏与性能模式，
/// 直接复用真实作品卡 [PtiloRealArtworkPreviewCard] 与桌面窗框实时预览。
class PtiloAppearanceLiveStage extends StatefulWidget {
  const PtiloAppearanceLiveStage({
    super.key,
    required this.controller,
    required this.settingsStore,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloAppearanceLiveStage> createState() =>
      _PtiloAppearanceLiveStageState();
}

class _PtiloAppearanceLiveStageState extends State<PtiloAppearanceLiveStage> {
  PtiloSettingsStore get _store => widget.settingsStore;

  bool _savingPerformance = false;
  bool _performanceSaveFailed = false;

  void _onChanged() {
    if (mounted) setState(() {});
  }

  @override
  void initState() {
    super.initState();
    _store.addListener(_onChanged);
    widget.controller.addListener(_onChanged);
  }

  @override
  void didUpdateWidget(PtiloAppearanceLiveStage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!identical(oldWidget.settingsStore, widget.settingsStore)) {
      oldWidget.settingsStore.removeListener(_onChanged);
      widget.settingsStore.addListener(_onChanged);
    }
    if (!identical(oldWidget.controller, widget.controller)) {
      oldWidget.controller.removeListener(_onChanged);
      widget.controller.addListener(_onChanged);
    }
  }

  @override
  void dispose() {
    _store.removeListener(_onChanged);
    widget.controller.removeListener(_onChanged);
    super.dispose();
  }

  VenireTitleBarStyle _readTitleBarStyle() => resolveVenireTitleBarStyle(
    transparent: _store.boolValue(ptiloTransparentTitleBarKey, false),
    fused: _store.boolValue(ptiloTransparentTitleBarFusedKey, false),
  );

  Future<void> _setTitleBarStyle(VenireTitleBarStyle style) async {
    if (style == _readTitleBarStyle()) return;
    await VenireWindowChromeScope.setStyleOf(context, style);
    await persistPtiloTitleBarStyle(
      style,
      setValue: (key, value) => _store.setValue(key, value),
    );
  }

  Future<void> _savePerformance(PtiloPerformanceProfile profile) async {
    if (_savingPerformance) return;
    setState(() {
      _savingPerformance = true;
      _performanceSaveFailed = false;
    });
    final saved = await _store.setValues(
      {PtiloPerformanceProfile.settingKey: profile.targetHz},
      optimistic: false,
      allowSnapshotFallback: false,
    );
    if (!mounted) return;
    setState(() {
      _savingPerformance = false;
      _performanceSaveFailed = !saved;
    });
  }

  String _titleBarShortLabel(BuildContext context, VenireTitleBarStyle style) =>
      switch (style) {
        VenireTitleBarStyle.native => ptiloL10n(context, '原生', 'Native'),
        VenireTitleBarStyle.transparent =>
          ptiloL10n(context, '透明', 'Transparent'),
        VenireTitleBarStyle.fused => ptiloL10n(context, '内嵌', 'Fused'),
      };

  String _titleBarSubtitle(BuildContext context, VenireTitleBarStyle style) =>
      switch (style) {
        VenireTitleBarStyle.native => ptiloL10n(
          context,
          '系统默认：占一行、有底色，内容从栏下方开始',
          'System default: solid top row, content starts below',
        ),
        VenireTitleBarStyle.transparent => ptiloL10n(
          context,
          '不画底色，内容背景透上来，栏仍占一行',
          'Translucent bar showing content behind, keeps its row',
        ),
        VenireTitleBarStyle.fused => ptiloL10n(
          context,
          '内容顶到窗口最上方，红绿灯浮在内容之上',
          'Content reaches top edge; traffic lights float above',
        ),
      };

  Widget _buildTrafficLights() {
    const colors = [
      Color(0xFFFF5F57),
      Color(0xFFFEBC2E),
      Color(0xFF28C840),
    ];
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        for (var i = 0; i < colors.length; i++) ...[
          if (i > 0) const SizedBox(width: 4),
          Container(
            width: 7,
            height: 7,
            decoration: BoxDecoration(
              color: colors[i],
              shape: BoxShape.circle,
            ),
          ),
        ],
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final translations = ptiloSettingTranslations(context);
    final shell = VenireShellScope.maybeOf(context);

    final savedLang = _store.stringValue('ui.language', '');
    final langCode = savedLang == 'ja'
        ? 'ja'
        : (translations.$meta.locale == AppLocale.enUs ? 'en' : 'zh');
    final detailCustom = loadPtiloDetailCustomization(_store);
    final detailDef = detailCustom.defaultConfig;
    final overrideCount = detailCustom.contextOverrides.length;

    final detailMode = switch (detailDef.presentationStyle) {
      PtiloDetailPresentationStyle.sidePanel => 'docked_right',
      PtiloDetailPresentationStyle.floatingCenter => 'floating_center',
      PtiloDetailPresentationStyle.domeSheet => 'dome_expand',
    };
    final sidebarLeft = detailDef.sidebarSide == PtiloDetailSidebarSide.left;
    final sidebarWidth = detailDef.sidebarWidth.round().clamp(280, 640);
    final pinSidebar = detailDef.sidebarPinned;
    final hideSingleTab = _store.boolValue(
      'appearance.hideSingleArtworkTab',
      true,
    );
    final showPlaceholder = _store.boolValue(
      'appearance.showDetailPlaceholder',
      true,
    );
    final shapeMorph = _store.boolValue('appearance.shapeMorphEnabled', true);
    final reducedMotion = _store.boolValue('appearance.reducedMotion', false);
    final motionTier = VenireMotionTier.resolveFromSettings(
      rawTier: _store.stringValue('appearance.motionTier', ''),
      legacyReducedMotion: reducedMotion,
      fallback: shell?.motionTier ?? VenireMotionTier.rich,
    );
    final spamFilter = widget.controller.danmakuSpamFilterEnabled;
    final titleBarStyle = _readTitleBarStyle();
    final showWindowChrome = venireWindowChromeSupported;

    final perfProfile = PtiloPerformanceProfile.read(_store);
    final autoSaver =
        perfProfile == PtiloPerformanceProfile.smooth &&
        PtiloPerformanceHost.efficientOf(context);
    final effectiveEfficient =
        autoSaver || perfProfile == PtiloPerformanceProfile.efficient;
    final effectiveHz = effectiveEfficient
        ? PtiloPerformanceProfile.efficient.targetHz
        : perfProfile.targetHz;

    final detailSidebarBlock = Container(
      width: 88,
      padding: const EdgeInsets.all(10),
      decoration: ShapeDecoration(
        color: scheme.secondaryContainer,
        shape: RoundedSuperellipseBorder(
          borderRadius: BorderRadius.circular(14),
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(
            pinSidebar ? 'Pin' : 'Float',
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: tt.labelSmall?.copyWith(
              fontSize: 10,
              fontWeight: FontWeight.w800,
              color: scheme.onSecondaryContainer,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            '${sidebarWidth}dp',
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: tt.labelSmall?.copyWith(
              fontSize: 10,
              color: scheme.onSecondaryContainer,
            ),
          ),
        ],
      ),
    );

    final detailPreviewContent = SizedBox(
      height: showWindowChrome ? 152 : 168,
      child: Stack(
        children: [
          Row(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (detailMode == 'docked_right' && sidebarLeft) ...[
                detailSidebarBlock,
                const SizedBox(width: 8),
              ],
              Expanded(
                child: Stack(
                  fit: StackFit.expand,
                  children: [
                    PtiloRealArtworkPreviewCard(
                      store: _store,
                      infoStyle: PtiloCardInfoStyle.overlay,
                      aspectMode: PtiloCardAspectMode.landscape,
                      artwork: ptiloSamplePreviewArtwork,
                      maxWidth: 268,
                      minWidth: 144,
                      height: showWindowChrome ? 148 : 160,
                      centered: false,
                    ),
                    Positioned(
                      top: 38,
                      left: 8,
                      right: 8,
                      child: VenirePreviewTarget(
                        id: 'danmaku',
                        child: Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 10,
                            vertical: 4,
                          ),
                          decoration: BoxDecoration(
                            color: scheme.surface.withValues(alpha: 0.90),
                            borderRadius: BorderRadius.circular(999),
                          ),
                          child: Text(
                            spamFilter
                                ? ptiloL10n(
                                    context,
                                    '弹幕流 · 已过滤水军',
                                    'Danmaku · Spam filtered',
                                  )
                                : ptiloL10n(
                                    context,
                                    '弹幕流 · 全部评论',
                                    'Danmaku · All comments',
                                  ),
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: tt.labelSmall?.copyWith(fontSize: 10),
                          ),
                        ),
                      ),
                    ),
                  ],
                ),
              ),
              if (detailMode == 'docked_right' && !sidebarLeft) ...[
                const SizedBox(width: 8),
                detailSidebarBlock,
              ],
            ],
          ),
          if (detailMode != 'docked_right')
            Align(
              alignment: detailMode == 'dome_expand'
                  ? Alignment.bottomCenter
                  : Alignment.center,
              child: Container(
                margin: const EdgeInsets.all(8),
                padding: const EdgeInsets.symmetric(
                  horizontal: 12,
                  vertical: 6,
                ),
                decoration: BoxDecoration(
                  color: scheme.primaryContainer,
                  borderRadius: BorderRadius.circular(14),
                ),
                child: Text(
                  detailMode == 'dome_expand'
                      ? t.ptilo.dome_expand
                      : t.ptilo.floating_center,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: tt.labelSmall?.copyWith(
                    color: scheme.onPrimaryContainer,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
            ),
        ],
      ),
    );

    final Widget previewFrame;
    if (!showWindowChrome) {
      previewFrame = VenirePreviewTarget(
        id: 'detail_layout',
        child: detailPreviewContent,
      );
    } else {
      final isFused = titleBarStyle == VenireTitleBarStyle.fused;
      final isTransparent = titleBarStyle == VenireTitleBarStyle.transparent;
      final titleBarChip = VenirePreviewTarget(
        id: 'window_chrome',
        child: Container(
          height: 22,
          padding: const EdgeInsets.symmetric(horizontal: 8),
          decoration: BoxDecoration(
            color: isFused
                ? scheme.surface.withValues(alpha: 0.72)
                : isTransparent
                ? scheme.surfaceContainerHighest.withValues(alpha: 0.35)
                : scheme.surfaceContainerHighest,
            borderRadius: isFused
                ? BorderRadius.circular(999)
                : const BorderRadius.vertical(top: Radius.circular(12)),
          ),
          child: Row(
            mainAxisSize: isFused ? MainAxisSize.min : MainAxisSize.max,
            children: [
              _buildTrafficLights(),
              const SizedBox(width: 6),
              Text(
                _titleBarShortLabel(context, titleBarStyle),
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: tt.labelSmall?.copyWith(
                  fontSize: 9.5,
                  fontWeight: FontWeight.w700,
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ],
          ),
        ),
      );

      previewFrame = Container(
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(14),
          border: Border.all(
            color: scheme.outlineVariant.withValues(alpha: 0.55),
          ),
        ),
        clipBehavior: Clip.antiAlias,
        child: isFused
            ? Stack(
                children: [
                  VenirePreviewTarget(
                    id: 'detail_layout',
                    child: detailPreviewContent,
                  ),
                  Positioned(
                    top: 6,
                    left: 6,
                    child: titleBarChip,
                  ),
                ],
              )
            : Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  titleBarChip,
                  Padding(
                    padding: const EdgeInsets.fromLTRB(4, 4, 4, 4),
                    child: VenirePreviewTarget(
                      id: 'detail_layout',
                      child: detailPreviewContent,
                    ),
                  ),
                ],
              ),
      );
    }

    final langLabel = switch (langCode) {
      'en' => 'English',
      'ja' => '日本語',
      _ => '简体中文',
    };
    final motionLabel = switch (motionTier) {
      VenireMotionTier.off => translations.ptilo.motion_tier_off,
      VenireMotionTier.reduced => translations.ptilo.motion_tier_reduced,
      VenireMotionTier.standard => translations.ptilo.motion_tier_standard,
      VenireMotionTier.rich => translations.ptilo.motion_tier_rich,
    };

    final stageCanvas = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Container(
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
          decoration: ShapeDecoration(
            color: scheme.surfaceContainerLow,
            shape: RoundedSuperellipseBorder(
              borderRadius: BorderRadius.circular(14),
              side: BorderSide(
                color: scheme.outlineVariant.withValues(alpha: 0.4),
              ),
            ),
          ),
          child: Row(
            children: [
              VenirePreviewTarget(
                id: 'language',
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(
                      Icons.translate_rounded,
                      size: 13,
                      color: scheme.primary,
                    ),
                    const SizedBox(width: 4),
                    Text(
                      langLabel,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: tt.labelSmall?.copyWith(
                        fontWeight: FontWeight.w800,
                        color: scheme.primary,
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(width: 8),
              Container(
                width: 1,
                height: 12,
                color: scheme.outlineVariant.withValues(alpha: 0.5),
              ),
              const SizedBox(width: 8),
              VenirePreviewTarget(
                id: 'motion',
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Container(
                      width: 8,
                      height: 8,
                      decoration: BoxDecoration(
                        color: motionTier == VenireMotionTier.off
                            ? scheme.outline
                            : scheme.tertiary,
                        borderRadius: BorderRadius.circular(
                          shapeMorph ? 2 : 999,
                        ),
                      ),
                    ),
                    const SizedBox(width: 4),
                    Text(
                      motionLabel,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: tt.labelSmall?.copyWith(
                        fontWeight: FontWeight.w700,
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
              const Spacer(),
              VenirePreviewTarget(
                id: 'performance',
                child: Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 7,
                    vertical: 2,
                  ),
                  decoration: BoxDecoration(
                    color: effectiveEfficient
                        ? scheme.secondaryContainer
                        : scheme.surfaceContainerHighest,
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(
                        effectiveEfficient
                            ? Icons.eco_rounded
                            : Icons.speed_rounded,
                        size: 11,
                        color: effectiveEfficient
                            ? scheme.onSecondaryContainer
                            : scheme.onSurfaceVariant,
                      ),
                      const SizedBox(width: 3),
                      Text(
                        '$effectiveHz Hz',
                        style: tt.labelSmall?.copyWith(
                          fontSize: 10,
                          fontWeight: FontWeight.w800,
                          color: effectiveEfficient
                              ? scheme.onSecondaryContainer
                              : scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 8),
        previewFrame,
      ],
    );

    return VenireSettingsLivePreview(
      // 宽屏用彩色引线完整标注，窄屏自动切换为同色编号；真开关与切换项原位直操。
      overflow: VenireLivePreviewOverflow.callout,
      key: const ValueKey('appearance_live_preview'),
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
          id: 'language',
          label: t.ptilo.interface_language_language,
          importance: 3,
          bentoWeight: 1.5,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: PtiloConnectedPillGroup<String>(
              expand: false,
              selectedValue: langCode,
              onSelected: (code) {
                if (code == 'ja') {
                  unawaited(_store.setValue('ui.language', 'ja'));
                } else {
                  ptiloApplySettingsLocale(
                    _store,
                    code == 'en' ? AppLocale.enUs : AppLocale.zhCn,
                  );
                }
              },
              options: [
                (
                  value: 'zh',
                  label: translations.ptilo.simplified_chinese,
                  icon: null,
                ),
                (value: 'en', label: 'English', icon: null),
                (value: 'ja', label: '日本語', icon: null),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'detail_layout',
          label: ptiloL10n(context, '详情布局与工具区', 'Detail Layout & Toolbar'),
          importance: 3,
          bentoWeight: 2.1,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    PtiloMiniBadgePill(
                      text: switch (detailMode) {
                        'floating_center' => t.ptilo.floating_center,
                        'dome_expand' => t.ptilo.dome_expand,
                        _ =>
                          sidebarLeft ? t.ptilo.dock_left : t.ptilo.dock_right,
                      },
                      bg: scheme.primaryContainer,
                      fg: scheme.onPrimaryContainer,
                    ),
                    PtiloMiniBadgePill(
                      text:
                          '${pinSidebar ? 'Pin' : 'Float'} · ${sidebarWidth}dp',
                      bg: scheme.surfaceContainerHighest,
                      fg: scheme.onSurfaceVariant,
                    ),
                    if (overrideCount > 0)
                      PtiloMiniBadgePill(
                        text: ptiloL10n(
                          context,
                          '$overrideCount 场景覆盖',
                          '$overrideCount overrides',
                        ),
                        bg: scheme.tertiaryContainer,
                        fg: scheme.onTertiaryContainer,
                      ),
                  ],
                ),
                const SizedBox(height: 6),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    PtiloExpressiveToggleChip(
                      label: ptiloL10n(context, '单作品隐藏标签栏', 'Hide Single Tab'),
                      icon: Icons.tab_unselected_rounded,
                      selected: hideSingleTab,
                      accentColor: scheme.primary,
                      onTap: () => unawaited(
                        _store.setValue(
                          'appearance.hideSingleArtworkTab',
                          !hideSingleTab,
                        ),
                      ),
                    ),
                    PtiloExpressiveToggleChip(
                      label: ptiloL10n(context, '空态占位面板', 'Empty Placeholder'),
                      icon: Icons.view_sidebar_outlined,
                      selected: showPlaceholder,
                      accentColor: scheme.secondary,
                      onTap: () => unawaited(
                        _store.setValue(
                          'appearance.showDetailPlaceholder',
                          !showPlaceholder,
                        ),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 6),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    FilledButton.tonalIcon(
                      key: const ValueKey('stage_jump_detail_live_settings'),
                      style: FilledButton.styleFrom(
                        visualDensity: VisualDensity.compact,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 6,
                        ),
                      ),
                      onPressed: () => showPtiloDetailLiveSettingsSheet(
                        editorCtx,
                        controller: widget.controller,
                        settingsStore: _store,
                      ),
                      icon: const GlyphIcon(AppGlyphs.sliders, size: 15),
                      label: Text(
                        ptiloL10n(context, '详情组件设置', 'Detail Settings'),
                      ),
                    ),
                    OutlinedButton.icon(
                      key: const ValueKey('settings_open_thumbnail_customize'),
                      style: OutlinedButton.styleFrom(
                        visualDensity: VisualDensity.compact,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 6,
                        ),
                      ),
                      onPressed: () =>
                          showPtiloThumbnailBarCustomizeDialog(editorCtx, _store),
                      icon: const GlyphIcon(AppGlyphs.columnsTwo, size: 14),
                      label: Text(
                        ptiloL10n(context, '缩略图底栏', 'Thumbnail Strip'),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'danmaku',
          label: t.ptilo.enable_shaft_spam_non_text_comment_filter,
          importance: 2,
          bentoWeight: 2.15,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '过滤水军弹幕', 'Filter Spam'),
                  icon: Icons.shield_outlined,
                  selected: spamFilter,
                  accentColor: scheme.primary,
                  onTap: () {
                    final next = !spamFilter;
                    widget.controller.toggleDanmakuSpamFilter(next);
                    unawaited(_store.setValue('danmaku.spamFilterEnabled', next));
                  },
                ),
                for (final src in DanmakuSource.values)
                  PtiloExpressiveToggleChip(
                    label: src.label,
                    selected: widget.controller.danmakuSources.contains(src),
                    accentColor: scheme.secondary,
                    onTap: () {
                      final next =
                          !widget.controller.danmakuSources.contains(src);
                      widget.controller.toggleDanmakuSource(src, next);
                      unawaited(
                        _store.setValue('danmaku.source.${src.name}', next),
                      );
                    },
                  ),
                OutlinedButton.icon(
                  key: const ValueKey('stage_jump_danmaku_control_sheet'),
                  style: OutlinedButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 5,
                    ),
                  ),
                  onPressed: () =>
                      showPtiloDanmakuControlSheet(editorCtx, widget.controller),
                  icon: const GlyphIcon(AppGlyphs.subtitles, size: 14),
                  label: Text(
                    ptiloL10n(context, '弹幕控制抽屉', 'Danmaku Sheet'),
                  ),
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'motion',
          label: translations.ptilo.motion_tier_title,
          importance: 3,
          bentoWeight: 2.15,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                PtiloConnectedPillGroup<VenireMotionTier>(
                  expand: false,
                  selectedValue: motionTier,
                  onSelected: (tier) => unawaited(
                    _store.updateAppearance(shell: shell, motionTier: tier),
                  ),
                  options: [
                    (
                      value: VenireMotionTier.off,
                      label: translations.ptilo.motion_tier_off,
                      icon: null,
                    ),
                    (
                      value: VenireMotionTier.reduced,
                      label: translations.ptilo.motion_tier_reduced,
                      icon: null,
                    ),
                    (
                      value: VenireMotionTier.standard,
                      label: translations.ptilo.motion_tier_standard,
                      icon: null,
                    ),
                    (
                      value: VenireMotionTier.rich,
                      label: translations.ptilo.motion_tier_rich,
                      icon: null,
                    ),
                  ],
                ),
                PtiloExpressiveToggleChip(
                  label: t.ptilo.md3e_shape_morphing_motion,
                  icon: Icons.auto_awesome_rounded,
                  selected: shapeMorph,
                  accentColor: scheme.tertiary,
                  onTap: () => unawaited(
                    _store.setValue('appearance.shapeMorphEnabled', !shapeMorph),
                  ),
                ),
              ],
            ),
          ),
        ),
        if (showWindowChrome)
          VenireLivePreviewItem(
            id: 'window_chrome',
            label: ptiloL10n(context, '桌面窗口标题栏', 'Desktop Window Title Bar'),
            importance: 2,
            bentoWeight: 2.1,
            visible: true,
            editorBuilder: (_) => Padding(
              padding: const EdgeInsets.only(top: 6),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  PtiloConnectedPillGroup<VenireTitleBarStyle>(
                    expand: false,
                    selectedValue: titleBarStyle,
                    onSelected: (style) => unawaited(_setTitleBarStyle(style)),
                    options: [
                      (
                        value: VenireTitleBarStyle.native,
                        label: _titleBarShortLabel(
                          context,
                          VenireTitleBarStyle.native,
                        ),
                        icon: Icons.crop_portrait_rounded,
                      ),
                      (
                        value: VenireTitleBarStyle.transparent,
                        label: _titleBarShortLabel(
                          context,
                          VenireTitleBarStyle.transparent,
                        ),
                        icon: Icons.gradient_rounded,
                      ),
                      (
                        value: VenireTitleBarStyle.fused,
                        label: _titleBarShortLabel(
                          context,
                          VenireTitleBarStyle.fused,
                        ),
                        icon: Icons.view_agenda_rounded,
                      ),
                    ],
                  ),
                  const SizedBox(height: 6),
                  Text(
                    _titleBarSubtitle(context, titleBarStyle),
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: tt.bodySmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
            ),
          ),
        VenireLivePreviewItem(
          id: 'performance',
          label: translations.ptilo.performance_title,
          importance: 2,
          bentoWeight: 2.1,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Semantics(
                  label: translations.ptilo.performance_title,
                  child: ConnectedButtonGroup.singleSelect<
                    PtiloPerformanceProfile
                  >(
                    key: const ValueKey('ptilo_performance_profile'),
                    size: ConnectedButtonSize.s,
                    selected: perfProfile,
                    options: [
                      ConnectedButtonOption(
                        value: PtiloPerformanceProfile.smooth,
                        label: Text(translations.ptilo.performance_smooth),
                        enabled: !_savingPerformance,
                      ),
                      ConnectedButtonOption(
                        value: PtiloPerformanceProfile.efficient,
                        label: Text(translations.ptilo.performance_efficient),
                        enabled: !_savingPerformance,
                      ),
                    ],
                    onChanged: _savePerformance,
                  ),
                ),
                const SizedBox(height: 6),
                Text(
                  autoSaver
                      ? translations.ptilo.performance_auto_saver
                      : translations.ptilo.performance_description,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: tt.bodySmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
                if (_performanceSaveFailed)
                  Padding(
                    padding: const EdgeInsets.only(top: 4),
                    child: Text(
                      translations.ptilo.performance_save_failed,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: tt.bodySmall?.copyWith(color: scheme.error),
                    ),
                  ),
              ],
            ),
          ),
        ),
      ],
      stageBuilder: (_) => VenirePreviewStage(
        key: const ValueKey('appearance_live_stage'),
        title: ptiloL10n(context, '外观与详情实时舞台', 'Appearance & Detail Live Stage'),
        subtitle: ptiloL10n(
          context,
          '点击语言、动效、帧率、窗框、详情布局或弹幕条原地调节；其余选项在引线中',
          'Tap language, motion, frame rate, title bar, detail layout or danmaku bar to edit',
        ),
        icon: Icons.tune_rounded,
        stage: stageCanvas,
      ),
    );
  }
}
