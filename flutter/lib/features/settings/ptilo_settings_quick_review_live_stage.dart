import 'dart:async';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_control_dial.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_presentation.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

/// 快速回顾实时预览舞台：
/// 直接复用真实信息流卡片 [PtiloRealArtworkPreviewCard]，按所选浏览布局与已读过滤实时排布。
class PtiloQuickReviewLiveStage extends StatefulWidget {
  const PtiloQuickReviewLiveStage({
    super.key,
    required this.controller,
    required this.settingsStore,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloQuickReviewLiveStage> createState() =>
      _PtiloQuickReviewLiveStageState();
}

class _PtiloQuickReviewLiveStageState extends State<PtiloQuickReviewLiveStage> {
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
  void didUpdateWidget(PtiloQuickReviewLiveStage oldWidget) {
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
    final review = widget.controller.quickReview;
    final prefs = review.preferences;
    final layout = ptiloQuickReviewPresentation(_store, review);
    final legacy = PtiloQuickReviewControlConfigStore.instance;
    final autoAdvance = _store.boolValue(
      ptiloCompleteBatchAdvancesKey,
      legacy.savedAutoAdvance ?? review.autoAdvance,
    );
    final autoEnter = _store.boolValue(
      'quickReview.autoEnterReview',
      legacy.savedAutoEnterReview ?? true,
    );

    void patchPrefs(Map<String, Object?> patch) =>
        unawaited(widget.controller.saveQuickReviewPreferencePatch(patch));

    final Widget realFeedPreview = switch (layout) {
      'stack' => SizedBox(
        height: 178,
        child: Stack(
          alignment: Alignment.center,
          children: [
            Transform.translate(
              offset: const Offset(16, 6),
              child: Transform.rotate(
                angle: 0.05,
                child: Opacity(
                  opacity: 0.65,
                  child: PtiloRealArtworkPreviewCard(
                    store: _store,
                    infoStyle: PtiloCardInfoStyle.overlay,
                    aspectMode: PtiloCardAspectMode.landscape,
                    artwork: ptiloSamplePreviewArtworkClean,
                    bookmarked: false,
                    maxWidth: 214,
                    minWidth: 144,
                    height: 152,
                  ),
                ),
              ),
            ),
            PtiloRealArtworkPreviewCard(
              store: _store,
              infoStyle: PtiloCardInfoStyle.overlay,
              aspectMode: PtiloCardAspectMode.landscape,
              artwork: ptiloSamplePreviewArtwork,
              maxWidth: 228,
              minWidth: 152,
              height: 162,
            ),
          ],
        ),
      ),
      'social' => PtiloRealArtworkPreviewCard(
        store: _store,
        infoStyle: PtiloCardInfoStyle.below,
        aspectMode: PtiloCardAspectMode.landscape,
        artwork: ptiloSamplePreviewArtwork,
        maxWidth: 276,
        minWidth: 164,
        height: 154,
      ),
      _ => Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(
            child: PtiloRealArtworkPreviewCard(
              store: _store,
              infoStyle: PtiloCardInfoStyle.overlay,
              aspectMode: layout == 'grid'
                  ? PtiloCardAspectMode.square
                  : PtiloCardAspectMode.portrait,
              artwork: ptiloSamplePreviewArtwork,
              maxWidth: 224,
              minWidth: 120,
              height: 162,
              centered: false,
            ),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: AnimatedOpacity(
              opacity: prefs.filterRead ? 1.0 : 0.48,
              duration: const Duration(milliseconds: 180),
              child: PtiloRealArtworkPreviewCard(
                store: _store,
                infoStyle: PtiloCardInfoStyle.overlay,
                aspectMode: layout == 'grid'
                    ? PtiloCardAspectMode.square
                    : PtiloCardAspectMode.masonry,
                artwork: ptiloSamplePreviewArtworkClean,
                bookmarked: false,
                metaBadge: prefs.filterRead
                    ? ptiloL10n(context, '未读', 'Unread')
                    : ptiloL10n(context, '已读', 'Read'),
                maxWidth: 224,
                minWidth: 120,
                height: 162,
                centered: false,
              ),
            ),
          ),
        ],
      ),
    };

    final stageCanvas = Column(
      crossAxisAlignment: CrossAxisAlignment.center,
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 8,
          alignment: WrapAlignment.center,
          children: [
            VenirePreviewTarget(
              id: 'layout',
              child: VenireStageStatusChip(
                label: switch (layout) {
                  'grid' => t.ptilo.grid,
                  'social' => t.ptilo.feed,
                  'stack' => t.ptilo.card_stack,
                  _ => t.ptilo.waterfall,
                },
                icon: Icons.dashboard_rounded,
                emphasized: true,
              ),
            ),
            VenirePreviewTarget(
              id: 'source',
              child: VenireStageStatusChip(
                label: '${prefs.source.name} · ${prefs.media.name}',
                icon: Icons.bolt_rounded,
              ),
            ),
            VenirePreviewTarget(
              id: 'filter_read',
              child: VenireStageStatusChip(
                label: prefs.filterRead
                    ? ptiloL10n(context, '仅未读', 'Unread Only')
                    : ptiloL10n(context, '含已读', 'All Items'),
                icon: Icons.check_circle_outline_rounded,
                emphasized: prefs.filterRead,
              ),
            ),
          ],
        ),
        const SizedBox(height: 12),
        realFeedPreview,
      ],
    );

    return VenireSettingsLivePreview(
      // 宽屏用彩色引线完整标注，窄屏自动切换为同色编号；真开关与切换项原位直操。
      overflow: VenireLivePreviewOverflow.callout,
      key: const ValueKey('quick_review_live_preview'),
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
          id: 'layout',
          label: ptiloL10n(context, '回顾浏览布局', 'Review Layout'),
          description: ptiloL10n(
            context,
            '单击在「瀑布流 → 网格 → 动态流 → 卡片栈」间循环切换，实时预览排布密度。',
            'Tap to cycle Waterfall → Grid → Feed → Card Stack and preview density live.',
          ),
          visible: true,
          interaction: VenireLivePreviewInteraction.cycle,
          onCycle: () {
            const order = ['masonry', 'grid', 'social', 'stack'];
            final idx = order.indexOf(layout);
            final next = order[(idx < 0 ? 0 : idx + 1) % order.length];
            unawaited(savePtiloQuickReviewPresentation(_store, review, next));
          },
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: PtiloConnectedPillGroup<String>(
              expand: false,
              selectedValue: layout,
              onSelected: (v) =>
                  unawaited(savePtiloQuickReviewPresentation(_store, review, v)),
              options: [
                (value: 'masonry', label: t.ptilo.waterfall, icon: null),
                (value: 'grid', label: t.ptilo.grid, icon: null),
                (value: 'social', label: t.ptilo.feed, icon: null),
                (value: 'stack', label: t.ptilo.card_stack, icon: null),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'source',
          label: ptiloL10n(context, '作品来源与类型', 'Source & Media Type'),
          visible: true,
          editorBuilder: (_) => Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const SizedBox(height: 6),
              PtiloConnectedPillGroup<QuickReviewSource>(
                expand: false,
                selectedValue: prefs.source,
                onSelected: (v) => patchPrefs({'source': v.name}),
                options: [
                  (
                    value: QuickReviewSource.following,
                    label: t.ptilo.following_feed,
                    icon: null,
                  ),
                  (
                    value: QuickReviewSource.bookmarks,
                    label: t.ptilo.bookmark,
                    icon: null,
                  ),
                  (
                    value: QuickReviewSource.history,
                    label: ptiloL10n(context, '历史', 'History'),
                    icon: null,
                  ),
                ],
              ),
              const SizedBox(height: 6),
              PtiloConnectedPillGroup<QuickReviewMedia>(
                expand: false,
                selectedValue: prefs.media,
                onSelected: (v) => patchPrefs({'media': v.name}),
                options: [
                  (
                    value: QuickReviewMedia.illustrations,
                    label: ptiloL10n(context, '仅图片', 'Images'),
                    icon: null,
                  ),
                  (
                    value: QuickReviewMedia.novels,
                    label: ptiloL10n(context, '仅小说', 'Novels'),
                    icon: null,
                  ),
                  (
                    value: QuickReviewMedia.both,
                    label: ptiloL10n(context, '全部', 'Both'),
                    icon: null,
                  ),
                ],
              ),
            ],
          ),
        ),
        VenireLivePreviewItem(
          id: 'filter_read',
          label: ptiloL10n(context, '过滤已读内容', 'Filter Already Read'),
          visible: prefs.filterRead,
          interaction: VenireLivePreviewInteraction.toggle,
          onVisibleChanged: (v) => patchPrefs({'filterRead': v}),
        ),
        VenireLivePreviewItem(
          id: 'open_detail',
          label: ptiloL10n(context, '点击图片进入详情页', 'Open Detail on Tap'),
          visible: prefs.openDetailOnImageTap,
          placement: VenireLivePreviewPlacement.callout,
          onVisibleChanged: (v) => patchPrefs({'openDetailOnImageTap': v}),
          editorBuilder: (_) => const SizedBox.shrink(),
        ),
        VenireLivePreviewItem(
          id: 'auto_advance',
          label: ptiloL10n(context, '完成后进入下一批', 'Auto Advance Batch'),
          visible: autoAdvance,
          placement: VenireLivePreviewPlacement.callout,
          onVisibleChanged: (v) =>
              unawaited(_store.setValue(ptiloCompleteBatchAdvancesKey, v)),
          editorBuilder: (_) => const SizedBox.shrink(),
        ),
        VenireLivePreviewItem(
          id: 'auto_enter',
          label: ptiloL10n(context, '进入时直接开始回顾', 'Auto-Start on Entry'),
          visible: autoEnter,
          placement: VenireLivePreviewPlacement.callout,
          onVisibleChanged: (v) =>
              unawaited(_store.setValue('quickReview.autoEnterReview', v)),
          editorBuilder: (_) => const SizedBox.shrink(),
        ),
      ],
      stageBuilder: (_) => VenirePreviewStage(
        key: const ValueKey('quick_review_live_stage'),
        title: ptiloL10n(context, '快速回顾实时舞台', 'Quick Review Live Stage'),
        subtitle: ptiloL10n(
          context,
          '点击布局、来源或已读过滤胶囊原地切换；流转节奏开关在侧边引线中',
          'Tap layout, source or read filter chips to edit in place; flow toggles sit in callouts',
        ),
        icon: Icons.bolt_rounded,
        stage: stageCanvas,
      ),
    );
  }
}
