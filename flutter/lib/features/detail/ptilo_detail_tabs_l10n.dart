import 'package:flutter/widgets.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart' as app;

import 'translation/i18n/detail_strings.g.dart';

extension PtiloDetailTabStrings on BuildContext {
  Translations$ptilo$zh_CN get detailStrings =>
      (ptiloSettingTranslations(this).$meta.locale == app.AppLocale.enUs
              ? DetailTranslationLocale.enUs.translations
              : DetailTranslationLocale.zhCn.translations)
          .ptilo;
}
