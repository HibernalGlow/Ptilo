import 'package:flutter/widgets.dart';

import 'i18n/strings.g.dart' as strings;

final _zh = strings.AppLocale.zhCn.buildSync();
final _en = strings.AppLocale.enUs.buildSync();

strings.Translations$ptilo$zh_CN telegramStringsForLanguage(
  String languageCode,
) => (languageCode == 'zh' ? _zh : _en).ptilo;

strings.Translations$ptilo$zh_CN telegramStrings(BuildContext context) =>
    context.t.ptilo;

extension TelegramLocale on BuildContext {
  strings.Translations get t =>
      Localizations.localeOf(this).languageCode == 'zh' ? _zh : _en;
}
