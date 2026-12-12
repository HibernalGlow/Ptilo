import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'ptilo_settings_sections.dart';
import 'ptilo_pawchive_account_card.dart';
import 'ptilo_pawchive_account_controller.dart';
import 'ptilo_settings_store.dart';
import '../../i18n/strings.g.dart';

Future<void> showPtiloPawchiveAccountDialog(
  BuildContext context, {
  required PtiloSettingsStore settingsStore,
  PtiloPawchiveAccountController? controller,
}) => showVenireOverlay<void>(
  context: context,
  builder: (context) => PtiloExpressiveDialogShell(
    key: const ValueKey('ptilo_site_login_pawchive'),
    title: context.t.ptilo.pawchive_account_title,
    maxWidth: 520,
    child: PtiloPawchiveAccountCard(
      settingsStore: settingsStore,
      controller: controller,
      showTitle: false,
    ),
  ),
);
