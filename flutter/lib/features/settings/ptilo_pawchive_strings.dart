import 'package:flutter/widgets.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'pawchive_i18n/strings.g.dart' as pawchive;

final _chinese = pawchive.AppLocale.zhCn.buildSync();
final _english = pawchive.AppLocale.enUs.buildSync();

extension PtiloPawchiveStrings on BuildContext {
  pawchive.Translations get pawchiveStrings =>
      t.$meta.locale.languageCode == 'en' ? _english : _chinese;
}
