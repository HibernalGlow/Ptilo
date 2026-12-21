import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_control_dial.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_presentation.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

/// 卡片栈回顾实时预览舞台：
/// 直接复用真实信息流卡片 [PtiloRealArtworkPreviewCard] 构建空间堆叠卡组。
class PtiloStackReviewLiveStage extends StatefulWidget {
  const PtiloStackReviewLiveStage({
    super.key,
    required this.controller,
    required this.settingsStore,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloStackReviewLiveStage> createState() =>
      _PtiloStackReviewLiveStageState();
}

class _PtiloStackReviewLiveStageState extends State<PtiloStackReviewLiveStage> {
  PtiloSettingsStore get _store => widget.settingsStore;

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
  void didUpdateWidget(PtiloStackReviewLiveStage oldWidget) {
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

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final review = widget.controller.quickReview;
    final enabled = ptiloQuickReviewPresentation(_store, review) == 'stack';
    final switchThreshold = _store
        .doubleValue('stackReview.switchThresholdFraction', 0.22)
        .clamp(0.10, 0.45);
    final expandThreshold = _store
        .doubleValue('stackReview.expandThresholdFraction', 0.38)
        .clamp(0.25, 0.60);

    final stageCanvas = SizedBox(
      height: 196,
      child: Stack(
        alignment: Alignment.center,
        children: [
          Transform.translate(
            offset: const Offset(20, 8),
            child: Transform.rotate(
              angle: 0.055,
              child: Opacity(
                opacity: 0.68,
                child: PtiloRealArtworkPreviewCard(
                  store: _store,
                  infoStyle: PtiloCardInfoStyle.minimal,
                  aspectMode: PtiloCardAspectMode.landscape,
                  artwork: ptiloSamplePreviewArtworkAlt,
                  bookmarked: false,
                  maxWidth: 224,
                  minWidth: 150,
                  height: 154,
                ),
              ),
            ),
          ),
          VenirePreviewTarget(
            id: 'stack_enabled',
            child: Transform.translate(
              offset: const Offset(-6, -2),
              child: PtiloRealArtworkPreviewCard(
                store: _store,
                infoStyle: PtiloCardInfoStyle.overlay,
                aspectMode: PtiloCardAspectMode.landscape,
                artwork: ptiloSamplePreviewArtwork,
                metaBadge: enabled
                    ? ptiloL10n(context, '卡片栈已启用', 'Stack Active')
                    : ptiloL10n(context, '默认瀑布流', 'Masonry Default'),
                maxWidth: 240,
                minWidth: 160,
                height: 164,
              ),
            ),
          ),
          Positioned(
            top: 8,
            child: VenirePreviewTarget(
              id: 'expand_threshold',
              child: Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 9,
                  vertical: 3,
                ),
                decoration: BoxDecoration(
                  color: scheme.secondaryContainer.withValues(alpha: 0.92),
                  borderRadius: BorderRadius.circular(999),
                  border: Border.all(
                    color: scheme.secondary.withValues(alpha: 0.45),
                  ),
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(
                      Icons.open_in_full_rounded,
                      size: 11,
                      color: scheme.onSecondaryContainer,
                    ),
                    const SizedBox(width: 4),
                    Text(
                      '${ptiloL10n(context, '展开', 'Expand')} ${(expandThreshold * 100).round()}%',
                      style: Theme.of(context).textTheme.labelSmall?.copyWith(
                        fontSize: 10,
                        fontWeight: FontWeight.w800,
                        color: scheme.onSecondaryContainer,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
          Positioned(
            bottom: 8,
            child: VenirePreviewTarget(
              id: 'switch_threshold',
              child: Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 3,
                ),
                decoration: BoxDecoration(
                  color: scheme.primaryContainer.withValues(alpha: 0.94),
                  borderRadius: BorderRadius.circular(999),
                  border: Border.all(
                    color: scheme.primary.withValues(alpha: 0.45),
                  ),
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(
                      Icons.swipe_rounded,
                      size: 11,
                      color: scheme.onPrimaryContainer,
                    ),
                    const SizedBox(width: 4),
                    Text(
                      '${ptiloL10n(context, '切卡', 'Switch')} ${(switchThreshold * 100).round()}%',
                      style: Theme.of(context).textTheme.labelSmall?.copyWith(
                        fontSize: 10,
                        fontWeight: FontWeight.w800,
                        color: scheme.onPrimaryContainer,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ],
      ),
    );

    return VenireSettingsLivePreview(
      // 宽屏用彩色引线完整标注，窄屏自动切换为同色编号；卡片栈本体支持原位点击开关。
      overflow: VenireLivePreviewOverflow.callout,
      key: const ValueKey('stack_review_live_preview'),
      strings: VenireLivePreviewStrings(
        show: ptiloL10n(context, '启用', 'Enable'),
        hidden: ptiloL10n(context, '关闭', 'Off'),
        close: ptiloL10n(context, '关闭', 'Close'),
        tapToToggle: ptiloL10n(context, '点击开关', 'Tap to toggle'),
      ),
      items: [
        VenireLivePreviewItem(
          id: 'switch_threshold',
          label: t.ptilo.card_switch_threshold,
          importance: 3,
          bentoWeight: 1.2,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: PtiloExpressiveScrubPill(
              label: ptiloL10n(context, '切卡阈值', 'Switch'),
              valueText: '${(switchThreshold * 100).round()}%',
              value: switchThreshold,
              min: 0.10,
              max: 0.45,
              divisions: 7,
              accentColor: scheme.primary,
              leading: VenireAutoGlyphIcon.fromIconData(
                Icons.swipe_rounded,
                size: 14,
                color: scheme.primary,
              ),
              onChanged: (v) => unawaited(
                _store.setValue('stackReview.switchThresholdFraction', v),
              ),
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'expand_threshold',
          label: t.ptilo.stack_expand_threshold,
          importance: 3,
          bentoWeight: 1.2,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: PtiloExpressiveScrubPill(
              label: ptiloL10n(context, '展开阈值', 'Expand'),
              valueText: '${(expandThreshold * 100).round()}%',
              value: expandThreshold,
              min: 0.25,
              max: 0.60,
              divisions: 7,
              accentColor: scheme.secondary,
              leading: VenireAutoGlyphIcon.fromIconData(
                Icons.open_in_full_rounded,
                size: 14,
                color: scheme.secondary,
              ),
              onChanged: (v) => unawaited(
                _store.setValue('stackReview.expandThresholdFraction', v),
              ),
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'stack_enabled',
          label: ptiloL10n(
            context,
            '卡片栈浏览形态',
            'Stack Presentation',
          ),
          importance: 2,
          bentoWeight: 1.5,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 8,
              runSpacing: 6,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '启用卡片栈模式', 'Enable Stack Mode'),
                  icon: Icons.layers_rounded,
                  selected: enabled,
                  accentColor: scheme.primary,
                  onTap: () => unawaited(
                    savePtiloQuickReviewPresentation(
                      _store,
                      review,
                      enabled ? 'masonry' : 'stack',
                    ),
                  ),
                ),
                FilledButton.tonalIcon(
                  key: const ValueKey('stage_jump_stack_review_options'),
                  style: FilledButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 6,
                    ),
                  ),
                  onPressed: () {
                    final original = review.preferences;
                    final legacy = PtiloQuickReviewControlConfigStore.instance;
                    final autoAdvance = _store.boolValue(
                      ptiloCompleteBatchAdvancesKey,
                      legacy.savedAutoAdvance ?? review.autoAdvance,
                    );
                    final autoEnter = _store.boolValue(
                      'quickReview.autoEnterReview',
                      legacy.savedAutoEnterReview ?? true,
                    );
                    showPtiloQuickReviewOptionsSheet(
                      context: editorCtx,
                      preferences: original,
                      hasAccount: widget.controller.accounts.any((a) => a.isActive),
                      hasBatch: review.currentBatch != null,
                      busy: !widget.controller.quickReviewReady || review.busy,
                      presentation: ptiloQuickReviewPresentation(_store, review),
                      onPresentationChange: (v) =>
                          savePtiloQuickReviewPresentation(_store, review, v),
                      autoAdvance: autoAdvance,
                      onAutoAdvanceChange: (v) => _store.setValues(
                        {ptiloCompleteBatchAdvancesKey: v},
                        optimistic: false,
                      ),
                      autoEnterReview: autoEnter,
                      onAutoEnterReviewChange: (v) => _store.setValues(
                        {'quickReview.autoEnterReview': v},
                        optimistic: false,
                      ),
                      controlStore: legacy,
                      saveError: () => review.error ?? t.ptilo.failed,
                      gridLabel: t.ptilo.grid,
                      onSave: (next) async {
                        final before = original.toJson();
                        final patch = {
                          for (final entry in next.toJson().entries)
                            if (before[entry.key] != entry.value)
                              entry.key: entry.value,
                        };
                        if (patch.isEmpty) return true;
                        return widget.controller.saveQuickReviewPreferencePatch(
                          patch,
                          refill: true,
                        );
                      },
                      onReset: review.resetRead,
                    );
                  },
                  icon: const GlyphIcon(AppGlyphs.sliders, size: 15),
                  label: Text(
                    ptiloL10n(context, '打开回顾布局设置', 'Open Review Options'),
                  ),
                ),
              ],
            ),
          ),
        ),
      ],
      stageBuilder: (_) => VenirePreviewStage(
        key: const ValueKey('stack_review_live_stage'),
        title: ptiloL10n(context, '卡片栈空间回顾舞台', 'Stack Review Live Stage'),
        subtitle: ptiloL10n(
          context,
          '点击切卡或展开阈值胶囊原地微调阻尼手势灵敏度',
          'Tap switch or expand threshold chips to tune gesture thresholds in place',
        ),
        icon: Icons.layers_outlined,
        stage: stageCanvas,
      ),
    );
  }
}
