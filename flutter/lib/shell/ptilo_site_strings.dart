import 'package:flutter/widgets.dart';

import 'site_i18n/strings.g.dart' as site;

final _zh = site.AppLocale.zhCn.buildSync();
final _en = site.AppLocale.enUs.buildSync();

site.Translations siteStrings(BuildContext context) =>
    siteStringsForLanguage(Localizations.localeOf(context).languageCode);

site.Translations siteStringsForLanguage(String languageCode) =>
    languageCode == 'zh' ? _zh : _en;
