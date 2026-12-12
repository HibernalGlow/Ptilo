import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_presentation.dart';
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
    final tt = Theme.of(context).textTheme;
    final review = widget.controller.quickReview;
    final enabled = ptiloQuickReviewPresentation(_store, review) == 'stack';
    final switchThreshold = _store
        .doubleValue('stackReview.switchThresholdFraction', 0.22)
        .clamp(0.10, 0.45);
    final expandThreshold = _store
        .doubleValue('stackReview.expandThresholdFraction', 0.38)
        .clamp(0.25, 0.60);

    final stageCanvas = Column(
      crossAxisAlignment: CrossAxisAlignment.center,
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 8,
          alignment: WrapAlignment.center,
          children: [
            VenirePreviewTarget(
              id: 'switch_threshold',
              child: VenireStageStatusChip(
                label:
                    '${ptiloL10n(context, '切卡', 'Switch')} ${(switchThreshold * 100).round()}%',
                icon: Icons.swipe_rounded,
                emphasized: true,
              ),
            ),
            VenirePreviewTarget(
              id: 'expand_threshold',
              child: VenireStageStatusChip(
                label:
                    '${ptiloL10n(context, '展开', 'Expand')} ${(expandThreshold * 100).round()}%',
                icon: Icons.open_in_full_rounded,
              ),
            ),
          ],
        ),
        const SizedBox(height: 14),
        VenirePreviewTarget(
          id: 'stack_enabled',
          child: SizedBox(
            height: 184,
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
                Transform.translate(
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
              ],
            ),
          ),
        ),
      ],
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
          visible: true,
          editorBuilder: (_) => Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                '${(switchThreshold * 100).round()}%',
                style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
              VenireSlider(
                value: switchThreshold,
                min: 0.10,
                max: 0.45,
                divisions: 7,
                onChanged: (v) => unawaited(
                  _store.setValue('stackReview.switchThresholdFraction', v),
                ),
              ),
            ],
          ),
        ),
        VenireLivePreviewItem(
          id: 'expand_threshold',
          label: t.ptilo.stack_expand_threshold,
          visible: true,
          editorBuilder: (_) => Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                '${(expandThreshold * 100).round()}%',
                style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
              VenireSlider(
                value: expandThreshold,
                min: 0.25,
                max: 0.60,
                divisions: 7,
                onChanged: (v) => unawaited(
                  _store.setValue('stackReview.expandThresholdFraction', v),
                ),
              ),
            ],
          ),
        ),
        VenireLivePreviewItem(
          id: 'stack_enabled',
          label: t.ptilo.enable_card_stack_spatial_review_mode,
          visible: enabled,
          interaction: VenireLivePreviewInteraction.toggle,
          onVisibleChanged: (v) => unawaited(
            savePtiloQuickReviewPresentation(
              _store,
              review,
              v ? 'stack' : 'masonry',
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
