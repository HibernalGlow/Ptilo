part of 'ptilo_detail_and_workspace_views.dart';

/// 气泡宿主里可能没有 MaterialLocalizations 祖先，宿主注册的创作者主页自带
/// AppBar/Scaffold 会因此报错；页面内 push 的子路由挂在最近的 Navigator 上，
/// 所以要在本地化之内再放一个嵌套 Navigator。已有本地化时原样返回。
Widget _wrapHostedCreatorPage(BuildContext context, Widget page) {
  if (Localizations.of<MaterialLocalizations>(
        context,
        MaterialLocalizations,
      ) !=
      null) {
    return page;
  }
  return Localizations(
    locale: Localizations.maybeLocaleOf(context) ?? const Locale('zh'),
    delegates: const [
      DefaultMaterialLocalizations.delegate,
      DefaultWidgetsLocalizations.delegate,
    ],
    child: Navigator(
      onGenerateRoute: (_) => MaterialPageRoute<void>(builder: (_) => page),
    ),
  );
}
