import 'package:flutter/widgets.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 跨模块查找已配置 WebDAV 账户的提供方（如 Rossi），零耦合复用账户凭据，绝不直接跨 import 模块源码。
VenireSharedWebDavCredentials? resolveSharedWebDavAccount(
  BuildContext context,
) {
  final shell = VenireShellScope.maybeOf(context);
  if (shell == null) return null;
  for (final module in shell.registeredModules) {
    if (module is VenireWebDavAccountProvider) {
      final creds = module.readSharedWebDavAccount();
      if (creds != null && creds.isConfigured) return creds;
    }
  }
  return null;
}

/// 规范化复用的 WebDAV 服务器地址（缺协议头时默认补 `https://`）。
String normalizeSharedWebDavHost(String rawHost) {
  final trimmed = rawHost.trim();
  if (trimmed.startsWith('http://') || trimmed.startsWith('https://')) {
    return trimmed;
  }
  return 'https://$trimmed';
}

/// 统一执行 Ptilo 完整 JSON 导入（兼容 `ShaftSettingsCompat` 与 `ptiloAccount`）：
/// - 完整设置（含顶层配置、`ptiloExtensions`、WebDAV 配置、搜索预设、Booru 站点与小组件布局）
///   写入纯血 Kotlin `settings.import`；
/// - 若快照包含 `ptiloAccount.refreshToken`，通过 `auth.login_refresh_token` 恢复 Pixiv 登录态，
///   不将账号凭据残留在普通设置快照内存里；
/// - 完成后刷新 `controller.hydrateFromBackend()`，由调用方同步刷新 `_loadSyncStatus()`。
Future<({bool ok, String message})> executePtiloJsonImport({
  required String rawJson,
  required String sourceLabel,
  required PtiloSettingsStore settingsStore,
  required PtiloWorkspaceController controller,
}) async {
  final outcome = await settingsStore.importFullJsonDetailed(rawJson);
  if (!outcome.ok) {
    return (ok: false, message: "Import failed: ${outcome.error ?? 'Invalid JSON or rejected by backend'}");
  }
  var accountNote = '';
  final refreshToken = outcome.accountRefreshToken;
  if (refreshToken != null && refreshToken.isNotEmpty) {
    final loginErr = await controller.loginWithRefreshToken(refreshToken);
    if (loginErr != null) {
      await controller.refreshLocalStateAfterSync();
    }
    accountNote = loginErr == null
        ? ' · Pixiv account restored in sync'
        : t.ptilo.settings_imported_but_account_restore_failed_loginerr(
            ph1: loginErr,
          );
  } else {
    await controller.hydrateFromBackend();
  }
  return (
    ok: true,
    message: t.ptilo
        .imported_from_sourcelabel_and_written_back_to_the_kotlin_backend_accountnote(
          ph1: sourceLabel,
          ph2: accountNote,
        ),
  );
}
