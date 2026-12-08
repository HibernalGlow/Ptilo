import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_performance.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

class PtiloPerformanceSettings extends StatefulWidget {
  const PtiloPerformanceSettings({super.key, required this.store});

  final PtiloSettingsStore store;

  @override
  State<PtiloPerformanceSettings> createState() =>
      _PtiloPerformanceSettingsState();
}

class _PtiloPerformanceSettingsState extends State<PtiloPerformanceSettings> {
  bool _saving = false;
  bool _saveFailed = false;

  Future<void> _save(PtiloPerformanceProfile profile) async {
    setState(() {
      _saving = true;
      _saveFailed = false;
    });
    final saved = await widget.store.setValues(
      {PtiloPerformanceProfile.settingKey: profile.targetHz},
      optimistic: false,
      // The legacy CMP import does not preserve Venire-only extension fields.
      allowSnapshotFallback: false,
    );
    if (!mounted) return;
    setState(() {
      _saving = false;
      _saveFailed = !saved;
    });
  }

  @override
  Widget build(BuildContext context) {
    final strings = ptiloSettingTranslations(context).ptilo;
    return ListenableBuilder(
      listenable: widget.store,
      builder: (context, _) {
        final selected = PtiloPerformanceProfile.read(widget.store);
        final autoSaver =
            selected == PtiloPerformanceProfile.smooth &&
            PtiloPerformanceHost.efficientOf(context);
        return PtiloSettingsGroupCard(
          title: strings.performance_title,
          subtitle: strings.performance_description,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Semantics(
                label: strings.performance_title,
                child: ConnectedButtonGroup.singleSelect<PtiloPerformanceProfile>(
                  key: const ValueKey('ptilo_performance_profile'),
                  size: ConnectedButtonSize.m,
                  selected: selected,
                  options: [
                    ConnectedButtonOption(
                      value: PtiloPerformanceProfile.smooth,
                      label: Text(strings.performance_smooth),
                      enabled: !_saving,
                    ),
                    ConnectedButtonOption(
                      value: PtiloPerformanceProfile.efficient,
                      label: Text(strings.performance_efficient),
                      enabled: !_saving,
                    ),
                  ],
                  onChanged: _save,
                ),
              ),
              if (autoSaver) Text(strings.performance_auto_saver),
              if (_saveFailed)
                Text(
                  strings.performance_save_failed,
                  style: TextStyle(color: Theme.of(context).colorScheme.error),
                ),
            ],
          ),
        );
      },
    );
  }
}
