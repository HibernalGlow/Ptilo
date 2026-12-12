part of 'ptilo_settings_panes_visual.dart';

extension _PtiloVisualSettingsQuickReviewPanes
    on _PtiloVisualSettingsDetailPaneState {
  List<Widget> _buildQuickReviewPane(BuildContext context) {
    final review = controller.quickReview;
    final prefs = review.preferences;
    final layout = ptiloQuickReviewPresentation(settingsStore, review);
    final legacy = PtiloQuickReviewControlConfigStore.instance;
    final autoAdvance = settingsStore.boolValue(
      ptiloCompleteBatchAdvancesKey,
      legacy.savedAutoAdvance ?? review.autoAdvance,
    );
    final autoEnterReview = settingsStore.boolValue(
      'quickReview.autoEnterReview',
      legacy.savedAutoEnterReview ?? true,
    );
    final batchSize = prefs.batchSize;

    void reportError(bool saved, String? error) {
      if (!saved && context.mounted) {
        VenireToast.show(
          context,
          error ?? t.ptilo.failed,
          tone: VenireTone.error,
        );
      }
    }

    Future<void> savePreferences(Map<String, Object?> patch) async {
      final saved = await controller.saveQuickReviewPreferencePatch(patch);
      reportError(saved, review.error);
    }

    Future<void> saveSetting(String key, bool value) async {
      final saved = await settingsStore.setValues({key: value}, optimistic: false);
      reportError(saved, settingsStore.lastError);
    }

    Future<void> saveLayout(String value) async {
      final saved = await savePtiloQuickReviewPresentation(settingsStore, review, value);
      reportError(saved, settingsStore.lastError);
    }

    return [
      VenireSettingsWideSlot(
        child: PtiloQuickReviewLiveStage(
          controller: controller,
          settingsStore: settingsStore,
        ),
      ),
      KeyedSubtree(
        key: _jumpKeys[0],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(context, '浏览与交互', 'Layout & Interaction'),
        ),
      ),
      Column(
        children: [
          PtiloSegmentedTile(
            index: 0,
            count: 4,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    GlyphIcon(AppGlyphs.dashboard, fill: 1.0, size: 20, color: Theme.of(context).colorScheme.onSurfaceVariant),
                    const SizedBox(width: 14),
                    Text(
                      ptiloL10n(context, '浏览布局', 'Browse Layout'),
                      style: Theme.of(context).textTheme.titleSmall
                          ?.copyWith(fontWeight: FontWeight.w700),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Padding(
                  padding: const EdgeInsets.only(left: 34),
                  child: PtiloConnectedPillGroup<String>(
                    keyPrefix: 'qr_layout',
                    selectedValue: layout,
                    onSelected: saveLayout,
                    options: [
                      (value: 'masonry', label: t.ptilo.waterfall, icon: null),
                      (value: 'grid', label: t.ptilo.grid, icon: null),
                      (value: 'social', label: t.ptilo.feed, icon: null),
                      (value: 'stack', label: t.ptilo.card_stack, icon: null),
                    ],
                  ),
                ),
              ],
            ),
          ),
          PtiloSegmentedSwitchTile(
            index: 1,
            count: 4,
            icon: Icons.view_day_outlined,
            title: ptiloL10n(context, '点击图片进入详情页', 'Open Detail on Image Tap'),
            subtitle: ptiloL10n(
              context,
              '关闭后点击图片只标记为已看，留在当前回顾批次',
              'When off, tapping marks read and stays in current batch',
            ),
            value: prefs.openDetailOnImageTap,
            onChanged: (v) => savePreferences({'openDetailOnImageTap': v}),
          ),
          PtiloSegmentedSwitchTile(
            index: 2,
            count: 4,
            icon: Icons.refresh_rounded,
            title: ptiloL10n(context, '完成后进入下一批', 'Auto Advance to Next Batch'),
            subtitle: ptiloL10n(
              context,
              '开启后点「完成」把整批标为已读，并直接开始下一批',
              'Mark batch read and advance to the next batch automatically',
            ),
            value: autoAdvance,
            onChanged: (v) => saveSetting(ptiloCompleteBatchAdvancesKey, v),
          ),
          PtiloSegmentedSwitchTile(
            index: 3,
            count: 4,
            icon: Icons.play_circle_outline_rounded,
            title: ptiloL10n(context, '进入时直接开始回顾', 'Auto-Start Review on Entry'),
            subtitle: ptiloL10n(
              context,
              '开启后进入回顾页若无活跃批次，自动开始回顾，跳过初始引导页',
              'Automatically start a review batch on entry without the intro screen',
            ),
            value: autoEnterReview,
            onChanged: (v) => saveSetting('quickReview.autoEnterReview', v),
          ),
        ],
      ),
      KeyedSubtree(
        key: _jumpKeys[1],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(context, '作品来源与已读过滤', 'Source & Read Filter'),
        ),
      ),
      Column(
        children: [
          PtiloSegmentedTile(
            index: 0,
            count: 3,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    GlyphIcon(AppGlyphs.bookmark, fill: 1.0, size: 20, color: Theme.of(context).colorScheme.onSurfaceVariant),
                    const SizedBox(width: 14),
                    Text(
                      ptiloL10n(context, '作品类型', 'Artwork Type'),
                      style: Theme.of(context).textTheme.titleSmall
                          ?.copyWith(fontWeight: FontWeight.w700),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Padding(
                  padding: const EdgeInsets.only(left: 34),
                  child: PtiloConnectedPillGroup<QuickReviewMedia>(
                    keyPrefix: 'qr_media',
                    selectedValue: prefs.media,
                    onSelected: (v) => savePreferences({'media': v.name}),
                    options: [
                      (
                        value: QuickReviewMedia.illustrations,
                        label: ptiloL10n(context, '仅图片', 'Images Only'),
                        icon: null,
                      ),
                      (
                        value: QuickReviewMedia.novels,
                        label: ptiloL10n(context, '仅小说', 'Novels Only'),
                        icon: null,
                      ),
                      (
                        value: QuickReviewMedia.both,
                        label: ptiloL10n(context, '图片与小说', 'Images & Novels'),
                        icon: null,
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          PtiloSegmentedTile(
            index: 1,
            count: 3,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    GlyphIcon(AppGlyphs.bolt, size: 20, color: Theme.of(context).colorScheme.onSurfaceVariant),
                    const SizedBox(width: 14),
                    Text(
                      ptiloL10n(context, '作品来源', 'Artwork Source'),
                      style: Theme.of(context).textTheme.titleSmall
                          ?.copyWith(fontWeight: FontWeight.w700),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Padding(
                  padding: const EdgeInsets.only(left: 34),
                  child: PtiloConnectedPillGroup<QuickReviewSource>(
                    keyPrefix: 'qr_source',
                    selectedValue: prefs.source,
                    onSelected: (v) => savePreferences({'source': v.name}),
                    options: [
                      (
                        value: QuickReviewSource.following,
                        label: t.ptilo.following_feed,
                        icon: null,
                      ),
                      (value: QuickReviewSource.bookmarks, label: t.ptilo.bookmark, icon: null),
                      (
                        value: QuickReviewSource.history,
                        label: ptiloL10n(context, '浏览历史', 'History'),
                        icon: null,
                      ),
                      (
                        value: QuickReviewSource.both,
                        label: ptiloL10n(
                          context,
                          '收藏与历史',
                          'Bookmarks & History',
                        ),
                        icon: null,
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          PtiloSegmentedSwitchTile(
            index: 2,
            count: 3,
            icon: Icons.check_rounded,
            title: ptiloL10n(context, '过滤已读内容', 'Filter Already Read'),
            subtitle: ptiloL10n(
              context,
              '跳过已看过的作品，仅展示未读内容',
              'Skip seen artworks and show unread only',
            ),
            value: prefs.filterRead,
            onChanged: (v) => savePreferences({'filterRead': v}),
          ),
        ],
      ),
      // 批次预览：布局 / 批次数量 / 已读过滤即时反映在下方缩略图。
      VenireSettingsWideSlot(
        child: PtiloQuickReviewBatchStage(
          layout: layout,
          filterRead: prefs.filterRead,
          onLayoutSelected: saveLayout,
          batchSize: batchSize,
        ),
      ),
      KeyedSubtree(
        key: _jumpKeys[2],
        child: PtiloSettingsGroupCard(
          title: t.ptilo.quick_review_batch_read_flow_control,
          subtitle: t
              .ptilo
              .sync_controls_for_quick_review_batch_size_and_auto_advance_policy,
          child: _QuickReviewBatchSizeEditor(
            key: ValueKey((review.accountId, batchSize)),
            savedSize: batchSize,
            enabled:
                controller.client.isLiveKotlinDaemon &&
                controller.quickReviewReady &&
                !review.busy,
            onSave: (size) async {
              final saved = await controller.saveQuickReviewBatchSize(size);
              reportError(saved, review.error);
            },
          ),
        ),
      ),
      // 公共悬浮轮盘与操控自定义（支持实时预览、停靠位置、手感与 5 槽位绑定）
      const PtiloQuickReviewControlDialCustomizer(
        key: ValueKey('settings_quick_review_control_dial_customizer'),
        keyPrefix: 'settings_qr_dial',
      ),
      KeyedSubtree(
        key: _jumpKeys[3],
        child: PtiloSegmentedTile(
          index: 0,
          count: 1,
          onTap: () => showPtiloResetDataDialog(
            context,
            title: ptiloL10n(context, '重置快速回顾已读记录？', 'Reset Read Records?'),
            message: ptiloL10n(
              context,
              '此操作将清空快速回顾的已读计数，保留收藏与关注状态。',
              'Clears quick-review read markers while keeping bookmarks & follows.',
            ),
            onConfirm: () => settingsStore.setValue('quickReview.readCount', 0),
          ),
          child: Row(
            children: [
              const GlyphIcon(AppGlyphs.reset, size: 20),
              const SizedBox(width: 14),
              Expanded(
                child: Text(
                  ptiloL10n(context, '重置已读记录', 'Reset Read History'),
                  style: Theme.of(context).textTheme.titleSmall
                      ?.copyWith(fontWeight: FontWeight.w700),
                ),
              ),
              const GlyphIcon(AppGlyphs.chevronForward),
            ],
          ),
        ),
      ),
    ];
  }

  List<Widget> _buildStackReviewPane(BuildContext context) {
    final review = controller.quickReview;
    final enabled = ptiloQuickReviewPresentation(settingsStore, review) == 'stack';
    final switchThreshold = settingsStore.doubleValue(
      'stackReview.switchThresholdFraction',
      0.22,
    );
    final expandThreshold = settingsStore.doubleValue(
      'stackReview.expandThresholdFraction',
      0.38,
    );
    return [
      VenireSettingsWideSlot(
        child: PtiloStackReviewLiveStage(
          controller: controller,
          settingsStore: settingsStore,
        ),
      ),
      PtiloSettingsGroupCard(
        title: t.ptilo.card_stack_spatial_review_engine_stackreviewengine,
        subtitle: t
            .ptilo
            .critically_damped_spring_dampingratio_1_0_and_dual_threshold_expand_tuning,
        child: Column(
          children: [
            PtiloSegmentedSwitchTile(
              index: 0,
              count: 1,
              title: t.ptilo.enable_card_stack_spatial_review_mode,
              value: enabled,
              onChanged: (v) async {
                final saved = await savePtiloQuickReviewPresentation(
                  settingsStore, review, v ? 'stack' : 'masonry',
                );
                if (!saved && context.mounted) {
                  final message = settingsStore.lastError ?? t.ptilo.failed;
                  VenireToast.show(context, message, tone: VenireTone.error);
                }
              },
            ),
            const SizedBox(height: 10),
            PtiloLabeledSliderRow(
              label: t.ptilo.card_switch_threshold,
              valueText: '${(switchThreshold * 100).round()}%',
              value: switchThreshold,
              min: 0.10,
              max: 0.45,
              divisions: 7,
              onChanged: (v) => settingsStore.setValue(
                'stackReview.switchThresholdFraction',
                v,
              ),
            ),
            const SizedBox(height: 8),
            PtiloLabeledSliderRow(
              label: t.ptilo.stack_expand_threshold,
              valueText: '${(expandThreshold * 100).round()}%',
              value: expandThreshold,
              min: 0.25,
              max: 0.60,
              divisions: 7,
              onChanged: (v) => settingsStore.setValue(
                'stackReview.expandThresholdFraction',
                v,
              ),
            ),
          ],
        ),
      ),
      const PtiloStackReviewPlaygroundPane(embedded: true),
    ];
  }
}

class _HeaderPill extends StatelessWidget {
  const _HeaderPill({required this.label});

  final String label;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: scheme.secondaryContainer,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        label,
        style: Theme.of(context).textTheme.labelSmall?.copyWith(
          color: scheme.onSecondaryContainer,
          fontWeight: FontWeight.w700,
        ),
      ),
    );
  }
}

/// The settings pane saves the account preference without starting a review.
class _QuickReviewBatchSizeEditor extends StatefulWidget {
  const _QuickReviewBatchSizeEditor({
    super.key,
    required this.savedSize,
    required this.enabled,
    required this.onSave,
  });

  final int savedSize;
  final bool enabled;
  final ValueChanged<int> onSave;

  @override
  State<_QuickReviewBatchSizeEditor> createState() =>
      _QuickReviewBatchSizeEditorState();
}

class _QuickReviewBatchSizeEditorState
    extends State<_QuickReviewBatchSizeEditor> {
  int? _size;

  @override
  Widget build(BuildContext context) {
    final size = _size;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        TextFormField(
          key: const ValueKey('quick_review_global_batch_size'),
          enabled: widget.enabled,
          initialValue: widget.savedSize == 0 ? '' : '${widget.savedSize}',
          keyboardType: TextInputType.number,
          onChanged: (value) => setState(() => _size = parseReviewSize(value)),
          decoration: InputDecoration(
            labelText: t.ptilo.artworks_per_batch,
            hintText: t.ptilo.unlimited,
          ),
        ),
        const SizedBox(height: 10),
        FilledButton(
          key: const ValueKey('quick_review_global_save_size'),
          onPressed: widget.enabled && size != null && size != widget.savedSize
              ? () => widget.onSave(size)
              : null,
          child: Text(t.ptilo.ws_save),
        ),
      ],
    );
  }
}
