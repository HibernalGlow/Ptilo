import 'dart:async';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_notifications/venire_notifications.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_flutter/core/ptilo_notifications.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

/// 通知与脉搏中枢实时预览舞台：
/// 直接复用真实通知组件 [VenireToastCard] 与真实作品卡片 [PtiloRealArtworkPreviewCard] 预览方位与样式。
class PtiloPulseHubLiveStage extends StatefulWidget {
  const PtiloPulseHubLiveStage({
    super.key,
    required this.settingsStore,
  });

  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloPulseHubLiveStage> createState() => _PtiloPulseHubLiveStageState();
}

class _PtiloPulseHubLiveStageState extends State<PtiloPulseHubLiveStage> {
  PtiloSettingsStore get _store => widget.settingsStore;

  void _onChanged() {
    if (mounted) setState(() {});
  }

  @override
  void initState() {
    super.initState();
    _store.addListener(_onChanged);
  }

  @override
  void didUpdateWidget(PtiloPulseHubLiveStage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!identical(oldWidget.settingsStore, widget.settingsStore)) {
      oldWidget.settingsStore.removeListener(_onChanged);
      widget.settingsStore.addListener(_onChanged);
    }
  }

  @override
  void dispose() {
    _store.removeListener(_onChanged);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    final inAppEnabled = _store.boolValue(
      'navigation.inAppNotificationsEnabled',
      true,
    );
    final resumeNotify = _store.boolValue(
      'navigation.inAppNotifyResumeProgress',
      true,
    );
    final notifPos = _store.stringValue(
      'navigation.topNotificationPosition',
      'TOP_BAR_OVERLAY',
    );
    final notifDuration = _store.intValue(
      'navigation.topNotificationDurationSeconds',
      0,
    );
    final sessionMuted = _store.boolValue(
      'navigation.inAppNotificationSessionMuted',
      false,
    );
    final pulseEnabled = _store.boolValue('navigation.pulseHubEnabled', true);
    final autoCarousel = _store.boolValue(
      'navigation.pulseHubAutoCarousel',
      true,
    );
    final interval = _store.intValue(
      'navigation.pulseHubCarouselIntervalSeconds',
      6,
    );

    final align = switch (notifPos) {
      'TOP_END' => Alignment.topRight,
      'BELOW_TOP_BAR' => Alignment.center,
      _ => Alignment.topCenter,
    };

    final toastSpec = resolveVenireToastOverlaySpec(
      PtiloNotificationBridge.readToastStyleConfig(
        _store,
      ).copyWith(durationMs: 0, maxWidth: 268),
    );

    final stageCanvas = Column(
      crossAxisAlignment: CrossAxisAlignment.center,
      children: [
        SizedBox(
          height: 184,
          child: Stack(
            children: [
              Positioned.fill(
                child: Padding(
                  padding: const EdgeInsets.only(top: 14),
                  child: Row(
                    children: [
                      Expanded(
                        child: PtiloRealArtworkPreviewCard(
                          store: _store,
                          infoStyle: PtiloCardInfoStyle.minimal,
                          aspectMode: PtiloCardAspectMode.square,
                          artwork: ptiloSamplePreviewArtwork,
                          maxWidth: 196,
                          minWidth: 112,
                          height: 148,
                          centered: false,
                        ),
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: PtiloRealArtworkPreviewCard(
                          store: _store,
                          infoStyle: PtiloCardInfoStyle.minimal,
                          aspectMode: PtiloCardAspectMode.square,
                          artwork: ptiloSamplePreviewArtwork,
                          bookmarked: false,
                          maxWidth: 196,
                          minWidth: 112,
                          height: 148,
                          centered: false,
                        ),
                      ),
                    ],
                  ),
                ),
              ),
              Align(
                alignment: align,
                child: VenirePreviewTarget(
                  id: 'notif_popup',
                  child: IgnorePointer(
                    child: Opacity(
                      opacity: inAppEnabled && !sessionMuted ? 1.0 : 0.48,
                      child: VenireToastCard(
                        title: inAppEnabled
                            ? (notifDuration <= 0
                                  ? ptiloL10n(
                                      context,
                                      '恢复进度 · 常驻',
                                      'Resume · Sticky',
                                    )
                                  : ptiloL10n(
                                      context,
                                      '恢复进度 · ${notifDuration}s',
                                      'Resume · ${notifDuration}s',
                                    ))
                            : ptiloL10n(context, '通知已关闭', 'Alerts Off'),
                        message: sessionMuted
                            ? ptiloL10n(context, '本次运行已勿扰', 'Muted this session')
                            : null,
                        icon: Icons.notifications_active_rounded,
                        spec: toastSpec,
                        onDismiss: () {},
                      ),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 10),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          alignment: WrapAlignment.center,
          children: [
            VenirePreviewTarget(
              id: 'pulse_hub',
              child: VenireStageStatusChip(
                label: pulseEnabled
                    ? '${ptiloL10n(context, '脉搏中枢', 'Pulse Hub')} · ${interval}s'
                    : ptiloL10n(context, '脉搏中枢关闭', 'Pulse Hub Off'),
                icon: Icons.monitor_heart_rounded,
                emphasized: pulseEnabled,
              ),
            ),
          ],
        ),
      ],
    );

    return VenireSettingsLivePreview(
      // 宽屏用引线完整标注，窄屏自动切换为编号列表。
      overflow: VenireLivePreviewOverflow.callout,
      key: const ValueKey('pulse_hub_live_preview'),
      strings: VenireLivePreviewStrings(
        show: ptiloL10n(context, '启用', 'Enable'),
        hidden: ptiloL10n(context, '关闭', 'Off'),
        close: ptiloL10n(context, '关闭', 'Close'),
      ),
      items: [
        VenireLivePreviewItem(
          id: 'notif_popup',
          label: ptiloL10n(context, '应用内通知与方位', 'In-App Alert Position'),
          visible: inAppEnabled,
          onVisibleChanged: (v) => unawaited(
            _store.setValue('navigation.inAppNotificationsEnabled', v),
          ),
          editorBuilder: (_) => Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const SizedBox(height: 6),
              PtiloConnectedPillGroup<String>(
                expand: false,
                selectedValue: notifPos,
                onSelected: (v) => unawaited(
                  _store.setValue('navigation.topNotificationPosition', v),
                ),
                options: [
                  (
                    value: 'TOP_BAR_OVERLAY',
                    label: t.ptilo.stage_notif_pos_overlay,
                    icon: null,
                  ),
                  (
                    value: 'BELOW_TOP_BAR',
                    label: t.ptilo.stage_notif_pos_below,
                    icon: null,
                  ),
                  (
                    value: 'TOP_END',
                    label: t.ptilo.stage_notif_pos_top_end,
                    icon: null,
                  ),
                ],
              ),
              const SizedBox(height: 6),
              PtiloConnectedPillGroup<int>(
                expand: false,
                selectedValue: notifDuration <= 0 ? 0 : notifDuration,
                onSelected: (v) => unawaited(
                  _store.setValue(
                    'navigation.topNotificationDurationSeconds',
                    v,
                  ),
                ),
                options: [
                  (
                    value: 0,
                    label: ptiloL10n(context, '常驻', 'Sticky'),
                    icon: null,
                  ),
                  (value: 5, label: '5s', icon: null),
                  (value: 8, label: '8s', icon: null),
                  (value: 12, label: '12s', icon: null),
                ],
              ),
            ],
          ),
        ),
        VenireLivePreviewItem(
          id: 'pulse_hub',
          label: t.ptilo.enable_pulse_hub,
          visible: pulseEnabled,
          onVisibleChanged: (v) =>
              unawaited(_store.setValue('navigation.pulseHubEnabled', v)),
          editorBuilder: (_) => Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                '${t.ptilo.carousel_interval}: ${interval}s',
                style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
              VenireSlider(
                value: interval.clamp(3, 20).toDouble(),
                min: 3,
                max: 20,
                divisions: 17,
                onChanged: (v) => unawaited(
                  _store.setValue(
                    'navigation.pulseHubCarouselIntervalSeconds',
                    v.round(),
                  ),
                ),
              ),
            ],
          ),
        ),
        VenireLivePreviewItem(
          id: 'resume_notify',
          label: ptiloL10n(context, '阅读进度恢复提示', 'Resume Progress Alert'),
          visible: resumeNotify,
          placement: VenireLivePreviewPlacement.callout,
          onVisibleChanged: (v) => unawaited(
            _store.setValue('navigation.inAppNotifyResumeProgress', v),
          ),
          editorBuilder: (_) => const SizedBox.shrink(),
        ),
        VenireLivePreviewItem(
          id: 'auto_carousel',
          label: t.ptilo.auto_carousel_notifications_quick_components,
          visible: autoCarousel,
          placement: VenireLivePreviewPlacement.callout,
          onVisibleChanged: (v) =>
              unawaited(_store.setValue('navigation.pulseHubAutoCarousel', v)),
          editorBuilder: (_) => const SizedBox.shrink(),
        ),
        VenireLivePreviewItem(
          id: 'session_muted',
          label: ptiloL10n(context, '本次运行勿扰', 'Session Do Not Disturb'),
          visible: sessionMuted,
          placement: VenireLivePreviewPlacement.callout,
          onVisibleChanged: (v) => unawaited(
            _store.setValue('navigation.inAppNotificationSessionMuted', v),
          ),
          editorBuilder: (_) => const SizedBox.shrink(),
        ),
      ],
      stageBuilder: (_) => VenirePreviewStage(
        key: const ValueKey('pulse_hub_live_stage'),
        title: ptiloL10n(context, '通知与脉搏中枢舞台', 'Notifications & Pulse Stage'),
        subtitle: ptiloL10n(
          context,
          '点击弹窗胶囊或脉搏状态条即可原地调整方位与轮播间隔',
          'Tap the alert capsule or pulse chip to adjust placement and cadence in place',
        ),
        icon: Icons.notifications_outlined,
        stage: stageCanvas,
      ),
    );
  }
}
