import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_notifications.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:venire_notifications/venire_notifications.dart';

void main() {
  test('PtiloNotificationBridge gates ambient topics via PtiloSettingsStore', () {
    final store = PtiloSettingsStore();
    addTearDown(store.dispose);

    final shown = <VenireNotifyEvent>[];
    final gateway = VenireNotifyGateway(renderer: shown.add);
    PtiloNotificationBridge.bindGateway(store, gateway: gateway);

    expect(
      gateway.submit(
        const VenireNotifyEvent(
          topic: PtiloNotifyTopics.syncRemoteOverwrite,
          title: 'Sync overwrite',
        ),
      ),
      isTrue,
    );
    expect(shown, hasLength(1));

    // Disable specific topic.
    PtiloNotificationBridge.setTopicEnabled(
      store,
      PtiloNotifyTopics.syncRemoteOverwrite,
      false,
    );
    expect(
      gateway.submit(
        const VenireNotifyEvent(
          topic: PtiloNotifyTopics.syncRemoteOverwrite,
          title: 'Sync overwrite 2',
        ),
      ),
      isFalse,
    );

    // Action feedback is never muted even when master switch is off.
    store.setValue('navigation.inAppNotificationsEnabled', false);
    expect(
      gateway.submit(
        const VenireNotifyEvent(
          topic: VenireNotifyTopic.action,
          title: 'Copied',
        ),
      ),
      isTrue,
    );
    expect(shown, hasLength(2));
  });

  test('PtiloNotificationBridge syncs style & center config from store', () {
    final store = PtiloSettingsStore();
    final center = VenireNotificationCenter();
    addTearDown(() {
      store.dispose();
      center.dispose();
    });

    store.setValue('navigation.topNotificationPosition', 'BELOW_TOP_BAR');
    store.setValue('navigation.topNotificationDurationSeconds', 12);
    store.setValue('navigation.inAppNotificationSessionMuted', true);

    PtiloNotificationBridge.syncCenter(store, center);
    expect(center.topPosition, VenireTopNotificationPosition.belowTopBar);
    expect(center.durationSeconds, 12);
    expect(center.sessionMuted, isTrue);

    final spec = resolveVenireToastOverlaySpec(
      PtiloNotificationBridge.readToastStyleConfig(store),
    );
    expect(spec.alignment, Alignment.topCenter);
    expect(spec.topInsetOffset, 56.0);
    expect(spec.duration, const Duration(seconds: 12));

    // Explicit 9-grid position overrides legacy topNotificationPosition.
    store.setValue('notifications.toast.position', 'bottomRight');
    final overridden = resolveVenireToastOverlaySpec(
      PtiloNotificationBridge.readToastStyleConfig(store),
    );
    expect(overridden.alignment, Alignment.bottomRight);
    expect(overridden.topInsetOffset, 0.0);
  });
}
