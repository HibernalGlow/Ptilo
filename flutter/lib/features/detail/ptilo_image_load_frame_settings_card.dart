import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_side_detail/venire_side_detail.dart';

import 'package:ptilo_flutter/features/detail/ptilo_side_detail_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

class PtiloImageLoadFrameSettingsCard extends StatelessWidget {
  const PtiloImageLoadFrameSettingsCard({
    super.key,
    required this.store,
    this.showPreview = true,
  });

  final PtiloSettingsStore store;
  final bool showPreview;

  @override
  Widget build(BuildContext context) {
    final language = ptiloSettingTranslations(context)
        .$meta
        .locale
        .languageCode;
    return PtiloSettingsGroupCard(
      key: const ValueKey('ptilo_image_load_frame_settings_card'),
      title: VenireImageLoadSettings.title(context, languageCode: language),
      child: ListenableBuilder(
        listenable: store,
        builder: (context, _) {
          final current = loadPtiloImageLoadFrameConfig(store);
          return VenireImageLoadSettings(
            languageCode: language,
            config: current,
            showPreview: showPreview,
            onChanged: (next) => _save(current, next),
          );
        },
      ),
    );
  }

  void _save(
    VenireImageLoadFrameConfig current,
    VenireImageLoadFrameConfig next,
  ) {
    if (current == next) return;
    store.setValues({
      if (next.enabled != current.enabled)
        kPtiloDetailImageLoadFrameEnabledKey: next.enabled,
      if (next.style != current.style)
        kPtiloDetailImageLoadFrameStyleKey: encodePtiloImageLoadFrameStyle(
          next.style,
        ),
      if (next.showCenterIndicator != current.showCenterIndicator)
        kPtiloDetailImageLoadFrameCenterIndicatorKey: next.showCenterIndicator,
      if (next.indicatorStyle != current.indicatorStyle)
        kPtiloDetailImageLoadFrameIndicatorStyleKey:
            encodePtiloImageLoadIndicatorStyle(next.indicatorStyle),
      if (next.showPercentage != current.showPercentage)
        kPtiloDetailImageLoadFrameShowPercentageKey: next.showPercentage,
    });
  }
}
