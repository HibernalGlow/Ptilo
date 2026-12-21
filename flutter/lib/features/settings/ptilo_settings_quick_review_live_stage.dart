import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_control_dial.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_presentation.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

/// 快速回顾实时预览舞台：
/// 直接复用真实信息流卡片 [PtiloRealArtworkPreviewCard] 预览当前回顾布局与已读过滤，
/// 并提供直达组件级自定义设置抽屉 [showPtiloQuickReviewOptionsSheet] 的快捷入口。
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

  void _openQuickReviewOptionsSheet(BuildContext sheetContext) {
    final review = widget.controller.quickReview;
    final original = review.preferences;
    final legacy = PtiloQuickReviewControlConfigStore.instance;
    final presentation = ptiloQuickReviewPresentation(_store, review);
    final autoAdvance = _store.boolValue(
      ptiloCompleteBatchAdvancesKey,
      legacy.savedAutoAdvance ?? review.autoAdvance,
    );
    final autoEnter = _store.boolValue(
      'quickReview.autoEnterReview',
      legacy.savedAutoEnterReview ?? true,
    );
    showPtiloQuickReviewOptionsSheet(
      context: sheetContext,
      preferences: original,
      hasAccount: widget.controller.accounts.any((a) => a.isActive),
      hasBatch: review.currentBatch != null,
      busy: !widget.controller.quickReviewReady || review.busy,
      presentation: presentation,
      onPresentationChange: (v) =>
          savePtiloQuickReviewPresentation(_store, review, v),
      autoAdvance: autoAdvance,
      onAutoAdvanceChange: (v) =>
          _store.setValues({ptiloCompleteBatchAdvancesKey: v}, optimistic: false),
      autoEnterReview: autoEnter,
      onAutoEnterReviewChange: (v) =>
          _store.setValues({'quickReview.autoEnterReview': v}, optimistic: false),
      controlStore: legacy,
      saveError: () => review.error ?? t.ptilo.failed,
      gridLabel: t.ptilo.grid,
      onSave: (next) async {
        final before = original.toJson();
        final patch = {
          for (final entry in next.toJson().entries)
            if (before[entry.key] != entry.value) entry.key: entry.value,
        };
        if (patch.isEmpty) return true;
        return widget.controller.saveQuickReviewPreferencePatch(
          patch,
          refill: true,
        );
      },
      onReset: review.resetRead,
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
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
              duration: context
                  .venireMotionRole(VenireMotionRole.surfaceBento)
                  .duration,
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
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        VenirePreviewTarget(
          id: 'source',
          child: Container(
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
                Icon(Icons.bolt_rounded, size: 13, color: scheme.primary),
                const SizedBox(width: 5),
                Expanded(
                  child: Text(
                    '${prefs.source.name} · ${prefs.media.name}',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ),
                PtiloMiniBadgePill(
                  text: prefs.filterRead
                      ? ptiloL10n(context, '仅未读', 'Unread Only')
                      : ptiloL10n(context, '含已读', 'All Items'),
                  bg: prefs.filterRead
                      ? scheme.primaryContainer
                      : scheme.surfaceContainerHighest,
                  fg: prefs.filterRead
                      ? scheme.onPrimaryContainer
                      : scheme.onSurfaceVariant,
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 10),
        VenirePreviewTarget(
          id: 'layout',
          child: realFeedPreview,
        ),
      ],
    );

    return VenireSettingsLivePreview(
      overflow: VenireLivePreviewOverflow.callout,
      key: const ValueKey('quick_review_live_preview'),
      strings: VenireLivePreviewStrings(
        show: ptiloL10n(context, '启用', 'Enable'),
        hidden: ptiloL10n(context, '关闭', 'Off'),
        close: ptiloL10n(context, '关闭', 'Close'),
        tapToToggle: ptiloL10n(context, '点击开关', 'Tap to toggle'),
        tapToCycleHoldDetails: ptiloL10n(
          context,
          '点击查看 · 组件内自定义',
          'Tap to inspect · Built into component',
        ),
      ),
      items: [
        VenireLivePreviewItem(
          id: 'layout',
          label: ptiloL10n(
            context,
            '回顾布局与交互',
            'Review Layout & Interaction',
          ),
          importance: 3,
          bentoWeight: 2.15,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                PtiloConnectedPillGroup<String>(
                  expand: false,
                  selectedValue: layout,
                  onSelected: (v) =>
                      savePtiloQuickReviewPresentation(_store, review, v),
                  options: [
                    (value: 'masonry', label: t.ptilo.waterfall, icon: null),
                    (value: 'grid', label: t.ptilo.grid, icon: null),
                    (value: 'social', label: t.ptilo.feed, icon: null),
                    (value: 'stack', label: t.ptilo.card_stack, icon: null),
                  ],
                ),
                const SizedBox(height: 6),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    PtiloExpressiveToggleChip(
                      label: ptiloL10n(context, '点图进详情', 'Tap → Detail'),
                      icon: Icons.open_in_new_rounded,
                      selected: prefs.openDetailOnImageTap,
                      accentColor: scheme.primary,
                      onTap: () => widget.controller.saveQuickReviewPreferencePatch(
                        {'openDetailOnImageTap': !prefs.openDetailOnImageTap},
                      ),
                    ),
                    FilledButton.tonalIcon(
                      key: const ValueKey('stage_jump_quick_review_options'),
                      style: FilledButton.styleFrom(
                        visualDensity: VisualDensity.compact,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 6,
                        ),
                      ),
                      onPressed: () => _openQuickReviewOptionsSheet(editorCtx),
                      icon: const GlyphIcon(AppGlyphs.sliders, size: 15),
                      label: Text(
                        ptiloL10n(context, '回顾组件设置', 'Review Options'),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'source',
          label: ptiloL10n(
            context,
            '来源、类型与已读过滤',
            'Source, Media & Read Filter',
          ),
          importance: 3,
          bentoWeight: 2.3,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                PtiloConnectedPillGroup<QuickReviewSource>(
                  expand: false,
                  selectedValue: prefs.source,
                  onSelected: (v) =>
                      widget.controller.saveQuickReviewPreferencePatch({
                        'source': v.name,
                      }),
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
                    (
                      value: QuickReviewSource.both,
                      label: ptiloL10n(context, '收藏+历史', 'Both'),
                      icon: null,
                    ),
                  ],
                ),
                const SizedBox(height: 6),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    PtiloConnectedPillGroup<QuickReviewMedia>(
                      expand: false,
                      selectedValue: prefs.media,
                      onSelected: (v) =>
                          widget.controller.saveQuickReviewPreferencePatch({
                            'media': v.name,
                          }),
                      options: [
                        (
                          value: QuickReviewMedia.illustrations,
                          label: ptiloL10n(context, '图片', 'Images'),
                          icon: null,
                        ),
                        (
                          value: QuickReviewMedia.novels,
                          label: ptiloL10n(context, '小说', 'Novels'),
                          icon: null,
                        ),
                        (
                          value: QuickReviewMedia.both,
                          label: ptiloL10n(context, '全部', 'All'),
                          icon: null,
                        ),
                      ],
                    ),
                    PtiloExpressiveToggleChip(
                      label: ptiloL10n(context, '过滤已读', 'Unread Only'),
                      icon: Icons.check_circle_outline_rounded,
                      selected: prefs.filterRead,
                      accentColor: scheme.secondary,
                      onTap: () => widget.controller.saveQuickReviewPreferencePatch(
                        {'filterRead': !prefs.filterRead},
                      ),
                    ),
                    OutlinedButton.icon(
                      key: const ValueKey('stage_jump_quick_review_source_options'),
                      style: OutlinedButton.styleFrom(
                        visualDensity: VisualDensity.compact,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 6,
                        ),
                      ),
                      onPressed: () => _openQuickReviewOptionsSheet(editorCtx),
                      icon: const GlyphIcon(AppGlyphs.sliders, size: 14),
                      label: Text(
                        ptiloL10n(context, '更多来源', 'More'),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'flow',
          label: ptiloL10n(
            context,
            '流转节奏与轮盘',
            'Batch Flow & Control Dial',
          ),
          importance: 2,
          bentoWeight: 1.75,
          visible: true,
          placement: VenireLivePreviewPlacement.callout,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '自动下一批', 'Auto Advance'),
                  icon: Icons.fast_forward_rounded,
                  selected: autoAdvance,
                  accentColor: scheme.primary,
                  onTap: () => _store.setValues(
                    {ptiloCompleteBatchAdvancesKey: !autoAdvance},
                    optimistic: false,
                  ),
                ),
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '进入直接开始', 'Auto Start'),
                  icon: Icons.play_circle_outline_rounded,
                  selected: autoEnter,
                  accentColor: scheme.tertiary,
                  onTap: () => _store.setValues(
                    {'quickReview.autoEnterReview': !autoEnter},
                    optimistic: false,
                  ),
                ),
                OutlinedButton.icon(
                  key: const ValueKey('stage_jump_quick_review_flow_options'),
                  style: OutlinedButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 6,
                    ),
                  ),
                  onPressed: () => _openQuickReviewOptionsSheet(editorCtx),
                  icon: const GlyphIcon(AppGlyphs.sliders, size: 14),
                  label: Text(
                    ptiloL10n(context, '轮盘与批次', 'Dial & Batch'),
                  ),
                ),
              ],
            ),
          ),
        ),
      ],
      stageBuilder: (_) => VenirePreviewStage(
        key: const ValueKey('quick_review_live_stage'),
        title: ptiloL10n(context, '快速回顾实时舞台', 'Quick Review Live Stage'),
        subtitle: ptiloL10n(
          context,
          '实时预览当前回顾排布；点击任意项可直达快速回顾组件内自带设置',
          'Live preview of active review layout; tap any item to jump to Quick Review options',
        ),
        icon: Icons.bolt_rounded,
        stage: stageCanvas,
      ),
    );
  }
}
