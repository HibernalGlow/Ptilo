import 'dart:async';

import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 通知试弹舞台：
/// 方位（覆盖顶栏 / 顶栏下方 / 右上角）与停留时长不再只是文字，
/// 点「试弹一条」会在迷你界面里按当前方位真实弹出，并按真实时长自动收起。
class PtiloPulseNotificationStage extends StatefulWidget {
  const PtiloPulseNotificationStage({super.key, required this.settingsStore});

  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloPulseNotificationStage> createState() =>
      _PtiloPulseNotificationStageState();
}

class _PtiloPulseNotificationStageState
    extends State<PtiloPulseNotificationStage> {
  bool _visible = false;
  Timer? _timer;

  PtiloSettingsStore get _store => widget.settingsStore;

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  void _fire() {
    final enabled = _store.boolValue(
      'navigation.inAppNotificationsEnabled',
      true,
    );
    final muted = _store.boolValue(
      'navigation.inAppNotificationSessionMuted',
      false,
    );
    if (!enabled || muted) {
      setState(() => _visible = false);
      return;
    }
    final seconds = _store.intValue(
      'navigation.topNotificationDurationSeconds',
      8,
    );
    _timer?.cancel();
    setState(() => _visible = true);
    if (seconds > 0) {
      _timer = Timer(Duration(seconds: seconds), () {
        if (mounted) setState(() => _visible = false);
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    final enabled = _store.boolValue(
      'navigation.inAppNotificationsEnabled',
      true,
    );
    final muted = _store.boolValue(
      'navigation.inAppNotificationSessionMuted',
      false,
    );
    final position = _store.stringValue(
      'navigation.topNotificationPosition',
      'TOP_BAR_OVERLAY',
    );
    final seconds = _store.intValue(
      'navigation.topNotificationDurationSeconds',
      8,
    );

    final alignment = switch (position) {
      'BELOW_TOP_BAR' => Alignment.topCenter,
      'TOP_END' => Alignment.topRight,
      _ => Alignment.topCenter,
    };
    final topInset = position == 'BELOW_TOP_BAR' ? 26.0 : 6.0;

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireStageStatusChip(
              label: switch (position) {
                'BELOW_TOP_BAR' => t.ptilo.stage_notif_pos_below,
                'TOP_END' => t.ptilo.stage_notif_pos_top_end,
                _ => t.ptilo.stage_notif_pos_overlay,
              },
              icon: Icons.place_rounded,
              emphasized: true,
            ),
            VenireStageStatusChip(
              label: seconds <= 0
                  ? t.ptilo.pulse_stage_sticky
                  : t.ptilo.pulse_stage_dismiss_in(ph1: seconds),
              icon: Icons.timer_outlined,
            ),
          ],
        ),
        const SizedBox(height: 10),
        SizedBox(
          height: 118,
          child: Container(
            decoration: BoxDecoration(
              color: scheme.surfaceContainerHigh,
              borderRadius: BorderRadius.circular(18),
            ),
            child: Stack(
              children: [
                // 迷你顶栏
                Positioned(
                  top: 6,
                  left: 8,
                  right: 8,
                  child: Container(
                    height: 14,
                    decoration: BoxDecoration(
                      color: scheme.surfaceContainerHighest,
                      borderRadius: BorderRadius.circular(999),
                    ),
                  ),
                ),
                // 迷你内容
                Positioned(
                  top: 34,
                  left: 8,
                  right: 8,
                  bottom: 8,
                  child: Row(
                    children: [
                      for (var i = 0; i < 3; i++) ...[
                        if (i > 0) const SizedBox(width: 6),
                        Expanded(
                          child: VenireStageArtworkTile(seed: i, radius: 10),
                        ),
                      ],
                    ],
                  ),
                ),
                if (!enabled || muted)
                  Center(
                    child: Text(
                      enabled
                          ? t.ptilo.pulse_stage_muted
                          : t.ptilo.pulse_stage_disabled,
                      style: tt.labelMedium?.copyWith(
                        color: scheme.onSurfaceVariant,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  )
                else
                  AnimatedAlign(
                    duration: VenireMotion.defaultEffects,
                    curve: VenireMotion.standardSpatialCurve,
                    alignment: alignment,
                    child: Padding(
                      padding: EdgeInsets.only(top: topInset),
                      child: AnimatedOpacity(
                        duration: VenireMotion.fastEffects,
                        opacity: _visible ? 1 : 0,
                        child: Container(
                          key: const ValueKey('pulse_stage_toast'),
                          margin: const EdgeInsets.symmetric(horizontal: 8),
                          padding: const EdgeInsets.symmetric(
                            horizontal: 10,
                            vertical: 7,
                          ),
                          decoration: BoxDecoration(
                            color: scheme.inverseSurface,
                            borderRadius: BorderRadius.circular(14),
                          ),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Icon(
                                Icons.bolt_rounded,
                                size: 14,
                                color: scheme.onInverseSurface,
                              ),
                              const SizedBox(width: 6),
                              Flexible(
                                child: Text(
                                  t.ptilo.pulse_stage_message,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: tt.labelSmall?.copyWith(
                                    color: scheme.onInverseSurface,
                                    fontWeight: FontWeight.w700,
                                  ),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                  ),
              ],
            ),
          ),
        ),
      ],
    );

    return VenirePreviewStage(
      key: const ValueKey('pulse_notification_stage'),
      title: t.ptilo.pulse_stage_title,
      subtitle: t.ptilo.pulse_stage_subtitle,
      icon: Icons.notifications_active_rounded,
      stage: stage,
      actions: [
        FilledButton.tonalIcon(
          key: const ValueKey('pulse_stage_fire'),
          onPressed: _fire,
          icon: const Icon(Icons.bolt_rounded, size: 16),
          label: Text(t.ptilo.pulse_stage_fire),
        ),
        TextButton.icon(
          key: const ValueKey('pulse_stage_dismiss'),
          onPressed: () {
            _timer?.cancel();
            setState(() => _visible = false);
          },
          icon: const Icon(Icons.close_rounded, size: 16),
          label: Text(t.ptilo.close),
        ),
      ],
    );
  }
}

/// 快速回顾批次预览：
/// 布局（瀑布流 / 信息流 / 卡片栈）、批次数量与已读过滤即时反映在下方批次缩略图。
class PtiloQuickReviewBatchStage extends StatelessWidget {
  const PtiloQuickReviewBatchStage({
    super.key,
    required this.settingsStore,
    this.batchSize = 100,
  });

  final PtiloSettingsStore settingsStore;
  final int batchSize;

  @override
  Widget build(BuildContext context) {
    final layout = settingsStore.stringValue('quickReview.layout', 'FEED');
    final filterRead = settingsStore.boolValue('quickReview.filterRead', true);
    final count = batchSize == 0 ? 12 : batchSize.clamp(1, 12);
    final unread = filterRead ? count : (count * 0.4).round().clamp(1, count);

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireStageStatusChip(
              label: switch (layout) {
                'MASONRY' => t.ptilo.waterfall,
                'STACK' => t.ptilo.card_stack,
                _ => t.ptilo.feed,
              },
              icon: Icons.grid_view_rounded,
              emphasized: true,
            ),
            VenireStageStatusChip(
              label: t.ptilo.qr_stage_batch_of(ph1: count, ph2: unread),
              icon: Icons.layers_rounded,
            ),
            VenireStageStatusChip(
              label: filterRead ? t.ptilo.qr_stage_unread : t.ptilo.qr_stage_read,
              icon: filterRead
                  ? Icons.mark_email_unread_rounded
                  : Icons.mark_email_read_rounded,
            ),
          ],
        ),
        const SizedBox(height: 10),
        SizedBox(height: 108, child: _buildLayout(layout, count, unread)),
      ],
    );

    final controls = Row(
      children: [
        VenireVisualOptionCard<String>(
          key: const ValueKey('qr_stage_layout_masonry'),
          value: 'MASONRY',
          selectedValue: layout,
          label: t.ptilo.waterfall,
          onSelected: (v) => settingsStore.setValue('quickReview.layout', v),
          preview: (ctx) => const _QrLayoutPreview(kind: 'MASONRY'),
        ),
        const SizedBox(width: 8),
        VenireVisualOptionCard<String>(
          key: const ValueKey('qr_stage_layout_feed'),
          value: 'FEED',
          selectedValue: layout,
          label: t.ptilo.feed,
          onSelected: (v) => settingsStore.setValue('quickReview.layout', v),
          preview: (ctx) => const _QrLayoutPreview(kind: 'FEED'),
        ),
        const SizedBox(width: 8),
        VenireVisualOptionCard<String>(
          key: const ValueKey('qr_stage_layout_stack'),
          value: 'STACK',
          selectedValue: layout,
          label: t.ptilo.card_stack,
          onSelected: (v) => settingsStore.setValue('quickReview.layout', v),
          preview: (ctx) => const _QrLayoutPreview(kind: 'STACK'),
        ),
      ],
    );

    return VenirePreviewStage(
      key: const ValueKey('quick_review_batch_stage'),
      title: t.ptilo.qr_stage_title,
      subtitle: t.ptilo.qr_stage_subtitle,
      icon: Icons.refresh_rounded,
      stage: stage,
      controls: controls,
      showTestHint: false,
    );
  }

  Widget _buildLayout(String layout, int count, int unread) {
    switch (layout) {
      case 'MASONRY':
        return GridView.builder(
          key: const ValueKey('qr_stage_masonry'),
          physics: const NeverScrollableScrollPhysics(),
          itemCount: count,
          gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
            crossAxisCount: 4,
            mainAxisSpacing: 6,
            crossAxisSpacing: 6,
          ),
          itemBuilder: (context, index) => VenireStageArtworkTile(
            seed: index,
            radius: 10,
            overlay: index < unread ? null : const _ReadDimOverlay(),
          ),
        );
      case 'STACK':
        return Center(
          child: SizedBox(
            width: 120,
            height: 104,
            child: Stack(
              alignment: Alignment.center,
              children: [
                for (var i = 0; i < 3; i++)
                  Transform.translate(
                    offset: Offset(i * 8.0 - 8, i * 5.0 - 5),
                    child: VenireStageArtworkTile(
                      seed: i,
                      width: 84,
                      height: 92,
                      radius: 16,
                      overlay: i == 2 && unread < count
                          ? const _ReadDimOverlay()
                          : null,
                    ),
                  ),
              ],
            ),
          ),
        );
      default:
        return ListView.separated(
          key: const ValueKey('qr_stage_feed'),
          itemCount: (count / 2).ceil(),
          separatorBuilder: (_, _) => const SizedBox(height: 6),
          itemBuilder: (context, index) => SizedBox(
            height: 46,
            child: Row(
              children: [
                VenireStageArtworkTile(
                  seed: index,
                  width: 64,
                  radius: 10,
                  overlay: index < unread ? null : const _ReadDimOverlay(),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Container(
                    decoration: BoxDecoration(
                      color: Theme.of(context).colorScheme.surfaceContainerHigh,
                      borderRadius: BorderRadius.circular(10),
                    ),
                  ),
                ),
              ],
            ),
          ),
        );
    }
  }
}

class _ReadDimOverlay extends StatelessWidget {
  const _ReadDimOverlay();

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      color: scheme.surface.withValues(alpha: 0.62),
      alignment: Alignment.center,
      child: Icon(
        Icons.check_rounded,
        size: 16,
        color: scheme.onSurfaceVariant,
      ),
    );
  }
}

class _QrLayoutPreview extends StatelessWidget {
  const _QrLayoutPreview({required this.kind});

  final String kind;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final fill = scheme.surfaceContainerHighest;
    final accent = scheme.primary;

    switch (kind) {
      case 'MASONRY':
        return Row(
          children: [
            for (var i = 0; i < 3; i++) ...[
              if (i > 0) const SizedBox(width: 3),
              Expanded(
                child: Column(
                  children: [
                    Expanded(
                      flex: i == 1 ? 7 : 11,
                      child: Container(
                        decoration: BoxDecoration(
                          color: i == 0 ? accent : fill,
                          borderRadius: BorderRadius.circular(4),
                        ),
                      ),
                    ),
                    const SizedBox(height: 3),
                    Expanded(
                      flex: i == 1 ? 11 : 7,
                      child: Container(
                        decoration: BoxDecoration(
                          color: fill,
                          borderRadius: BorderRadius.circular(4),
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ],
        );
      case 'STACK':
        return Center(
          child: SizedBox(
            width: 44,
            height: 34,
            child: Stack(
              alignment: Alignment.center,
              children: [
                for (var i = 0; i < 3; i++)
                  Transform.translate(
                    offset: Offset(i * 4.0 - 4, i * 2.0 - 2),
                    child: Container(
                      width: 30,
                      height: 26,
                      decoration: BoxDecoration(
                        color: i == 2 ? accent : fill,
                        borderRadius: BorderRadius.circular(6),
                      ),
                    ),
                  ),
              ],
            ),
          ),
        );
      default:
        return Column(
          children: [
            for (var i = 0; i < 2; i++) ...[
              if (i > 0) const SizedBox(height: 3),
              Expanded(
                child: Row(
                  children: [
                    Container(
                      width: 12,
                      decoration: BoxDecoration(
                        color: i == 0 ? accent : fill,
                        borderRadius: BorderRadius.circular(4),
                      ),
                    ),
                    const SizedBox(width: 4),
                    Expanded(
                      child: Container(
                        decoration: BoxDecoration(
                          color: fill,
                          borderRadius: BorderRadius.circular(4),
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ],
        );
    }
  }
}
