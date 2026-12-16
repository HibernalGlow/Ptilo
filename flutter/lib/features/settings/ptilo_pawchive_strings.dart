import 'package:flutter/widgets.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_service.dart'
    show PawchiveAccountError;

import 'pawchive_i18n/strings.g.dart' as pawchive;
import 'ptilo_pawchive_account_controller.dart' show PtiloPawchiveWorkImport;

final _chinese = pawchive.AppLocale.zhCn.buildSync();
final _english = pawchive.AppLocale.enUs.buildSync();

extension PtiloPawchiveStrings on BuildContext {
  pawchive.Translations get pawchiveStrings =>
      t.$meta.locale.languageCode == 'en' ? _english : _chinese;

  String pawchiveAccountErrorMessage(PawchiveAccountError error) {
    final strings = t.ptilo;
    return switch (error) {
      PawchiveAccountError.emptyInput => strings.pawchive_err_empty,
      PawchiveAccountError.invalidCredentials =>
        strings.pawchive_err_credentials,
      PawchiveAccountError.sessionExpired => strings.pawchive_err_expired,
      PawchiveAccountError.server => strings.pawchive_err_server,
      PawchiveAccountError.network => strings.pawchive_err_network,
    };
  }

  String pawchiveWorkImportMessage(PtiloPawchiveWorkImport result) {
    final strings = pawchiveStrings;
    if (result.added == 0 && result.existing == 0 && result.skipped == 0) {
      return strings.workFavoritesEmpty;
    }
    final imported = strings.worksImported(
      added: result.added,
      existing: result.existing,
    );
    return result.skipped == 0
        ? imported
        : '$imported ${strings.worksSkipped(count: result.skipped)}';
  }
}
