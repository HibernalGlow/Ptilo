import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:venire_media_player/venire_media_player.dart';

const ptiloUgoiraOverlayKey = 'ptiloExtensions.detail.ugoiraProgressOverlay';

bool ptiloUgoiraOverlay(PtiloSettingsStore? store) =>
    store?.boolValue(ptiloUgoiraOverlayKey, false) ?? false;

class PtiloUgoiraSettings extends StatelessWidget {
  const PtiloUgoiraSettings({super.key, required this.store});

  final PtiloSettingsStore store;

  @override
  Widget build(BuildContext context) {
    final labels = animationStrings(context);
    return PtiloSettingsGroupCard(
      title: labels.animationBarPosition,
      child: ListenableBuilder(
        listenable: store,
        builder: (context, _) => PtiloConnectedPillGroup<bool>(
          keyPrefix: 'detail_ugoira_overlay',
          selectedValue: ptiloUgoiraOverlay(store),
          onSelected: (inside) => store.setValue(ptiloUgoiraOverlayKey, inside),
          options: [
            (
              value: false,
              label: labels.animationBelow,
              icon: Icons.vertical_split_rounded,
            ),
            (
              value: true,
              label: labels.animationInside,
              icon: Icons.picture_in_picture_alt_rounded,
            ),
          ],
        ),
      ),
    );
  }
}
