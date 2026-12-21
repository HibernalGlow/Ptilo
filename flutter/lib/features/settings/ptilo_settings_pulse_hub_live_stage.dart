import 'dart:async';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_notifications/venire_notifications.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_flutter/core/ptilo_notifications.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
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
        const SizedBox(height: 8),
        VenirePreviewTarget(
          id: 'pulse_hub',
          child: Opacity(
            opacity: pulseEnabled ? 1.0 : 0.48,
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
              decoration: ShapeDecoration(
                color: scheme.surfaceContainerLow,
                shape: RoundedSuperellipseBorder(
                  borderRadius: BorderRadius.circular(14),
                  side: BorderSide(
                    color: scheme.outlineVariant.withValues(alpha: 0.45),
                  ),
                ),
              ),
              child: Row(
                children: [
                  Container(
                    width: 8,
                    height: 8,
                    decoration: BoxDecoration(
                      color: pulseEnabled ? scheme.primary : scheme.outline,
                      shape: BoxShape.circle,
                    ),
                  ),
                  const SizedBox(width: 7),
                  Expanded(
                    child: Text(
                      pulseEnabled
                          ? ptiloL10n(
                              context,
                              '脉搏中枢 · ${autoCarousel ? '自动轮播' : '手动'}',
                              'Pulse Hub · ${autoCarousel ? 'Auto' : 'Manual'}',
                            )
                          : ptiloL10n(context, '脉搏中枢已关闭', 'Pulse Hub Off'),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context).textTheme.labelSmall?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                  Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      for (var i = 0; i < 3; i++)
                        Container(
                          width: i == 0 ? 12 : 4,
                          height: 4,
                          margin: const EdgeInsets.only(right: 3),
                          decoration: BoxDecoration(
                            color: i == 0
                                ? scheme.primary
                                : scheme.outlineVariant,
                            borderRadius: BorderRadius.circular(999),
                          ),
                        ),
                    ],
                  ),
                  const SizedBox(width: 4),
                  PtiloMiniBadgePill(
                    text: '${interval}s',
                    bg: scheme.primaryContainer,
                    fg: scheme.onPrimaryContainer,
                  ),
                ],
              ),
            ),
          ),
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
          importance: 3,
          bentoWeight: 2.1,
          visible: true,
          editorBuilder: (editorCtx) => Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const SizedBox(height: 4),
              Wrap(
                spacing: 6,
                runSpacing: 5,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  PtiloExpressiveToggleChip(
                    label: ptiloL10n(context, '应用内通知', 'In-App Alerts'),
                    icon: Icons.notifications_active_rounded,
                    selected: inAppEnabled,
                    accentColor: scheme.primary,
                    onTap: () => unawaited(
                      _store.setValue(
                        'navigation.inAppNotificationsEnabled',
                        !inAppEnabled,
                      ),
                    ),
                  ),
                  PtiloExpressiveToggleChip(
                    label: ptiloL10n(context, '阅读进度恢复', 'Resume Alert'),
                    icon: Icons.history_rounded,
                    selected: resumeNotify,
                    accentColor: scheme.secondary,
                    onTap: () => unawaited(
                      _store.setValue(
                        'navigation.inAppNotifyResumeProgress',
                        !resumeNotify,
                      ),
                    ),
                  ),
                  PtiloExpressiveToggleChip(
                    label: ptiloL10n(context, '本次运行勿扰', 'Session Mute'),
                    icon: Icons.notifications_off_rounded,
                    selected: sessionMuted,
                    accentColor: scheme.tertiary,
                    onTap: () => unawaited(
                      _store.setValue(
                        'navigation.inAppNotificationSessionMuted',
                        !sessionMuted,
                      ),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 4),
              Wrap(
                spacing: 6,
                runSpacing: 5,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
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
                      (value: 20, label: '20s', icon: null),
                    ],
                  ),
                  FilledButton.tonalIcon(
                    style: FilledButton.styleFrom(
                      visualDensity: VisualDensity.compact,
                      padding: const EdgeInsets.symmetric(
                        horizontal: 10,
                        vertical: 6,
                      ),
                    ),
                    onPressed: () {
                      VenireToast.show(
                        editorCtx,
                        ptiloL10n(
                          editorCtx,
                          '应用内通知试弹 · 方位已生效',
                          'Test alert · Placement applied',
                        ),
                      );
                    },
                    icon: const GlyphIcon(AppGlyphs.bolt, size: 14),
                    label: Text(ptiloL10n(context, '试弹', 'Test')),
                  ),
                ],
              ),
            ],
          ),
        ),
        VenireLivePreviewItem(
          id: 'pulse_hub',
          label: t.ptilo.enable_pulse_hub,
          importance: 3,
          bentoWeight: 2.15,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    PtiloExpressiveToggleChip(
                      label: ptiloL10n(context, '启用脉搏中枢', 'Enable Pulse Hub'),
                      icon: Icons.monitor_heart_rounded,
                      selected: pulseEnabled,
                      accentColor: scheme.primary,
                      onTap: () => unawaited(
                        _store.setValue(
                          'navigation.pulseHubEnabled',
                          !pulseEnabled,
                        ),
                      ),
                    ),
                    PtiloExpressiveToggleChip(
                      label: ptiloL10n(context, '自动轮播', 'Auto Carousel'),
                      icon: Icons.autorenew_rounded,
                      selected: autoCarousel,
                      accentColor: scheme.secondary,
                      onTap: () => unawaited(
                        _store.setValue(
                          'navigation.pulseHubAutoCarousel',
                          !autoCarousel,
                        ),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 6),
                PtiloExpressiveScrubPill(
                  label: t.ptilo.carousel_interval,
                  valueText: '${interval}s',
                  value: interval.clamp(3, 20).toDouble(),
                  min: 3,
                  max: 20,
                  divisions: 17,
                  accentColor: scheme.primary,
                  leading: VenireAutoGlyphIcon.fromIconData(
                    Icons.monitor_heart_rounded,
                    size: 14,
                    color: scheme.primary,
                  ),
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
