import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_dialog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_sources_mixin.dart';

import 'package:ptilo_flutter/workspace/ptilo_qjs_site_bridge.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import '../../shell/ptilo_site_strings.dart';

String? ptiloOfficialLoginUrl(String id, {String? baseUrl}) {
  final normalized = id.toLowerCase();
  final path = switch (normalized) {
    'danbooru' || 'booru.danbooru' => '/session/new',
    'aibooru' || 'booru.aibooru' => '/session/new',
    'gelbooru' || 'booru.gelbooru' => '/index.php?page=account&s=login',
    'pawchive' || 'pawarchive' || 'prisma.pawchive' => '/authentication/login',
    'kemono' || 'prisma.kemono' => '/authentication/login',
    _ => null,
  };
  if (path == null) return null;
  final custom = baseUrl?.trim().replaceFirst(RegExp(r'/+$'), '');
  if (custom != null && custom.isNotEmpty) return '$custom$path';
  final host = switch (normalized) {
    'danbooru' || 'booru.danbooru' => 'danbooru.donmai.us',
    'aibooru' || 'booru.aibooru' => 'aibooru.online',
    'gelbooru' || 'booru.gelbooru' => 'gelbooru.com',
    'pawchive' || 'pawarchive' || 'prisma.pawchive' => 'pawchive.pw',
    'kemono' || 'prisma.kemono' => 'kemono.cr',
    _ => null,
  };
  if (host == null) return null;
  return 'https://$host$path';
}

/// 站点是否支持四级评级中的 `sensitive`（Danbooru / AIBooru / Gelbooru）。
bool ptiloSupportsSensitiveRating(String id) => switch (id.toLowerCase()) {
  'danbooru' ||
  'booru.danbooru' ||
  'aibooru' ||
  'booru.aibooru' ||
  'gelbooru' ||
  'booru.gelbooru' => true,
  _ => false,
};

/// 站点登录弹窗内的获取凭据提示。
String? ptiloSiteAuthHint(String id) => switch (id.toLowerCase()) {
  'danbooru' ||
  'booru.danbooru' => '在站点「My Account → API Key」生成 API Key；登录后可突破匿名 2 标签搜索限制。',
  'aibooru' ||
  'booru.aibooru' => 'AIBooru 基于 Danbooru2，使用用户名 + API Key 登录（个人账户页生成）。',
  'gelbooru' ||
  'booru.gelbooru' => '在站点「My Account → Options」底部查看 API Key 与 User ID，启用高速 JSON 搜索。',
  'kemono' ||
  'prisma.kemono' => '登录后从浏览器复制 session Cookie 粘贴到下方，保存时将通过收藏接口验证有效性。',
  _ => null,
};

/// Which credential fields a site needs (mirrors Rust `booruflow_adapters`).
enum PtiloSiteAuthStyle { pawchive, loginApiKey, apiKeyUserId, cookieOnly }

/// Rust engine for credential verification.
String? ptiloCredentialVerificationEngine(String siteId) =>
    PtiloExternalSourcesMixin.resolveRustEngineForSource(siteId);

PtiloSiteAuthStyle ptiloSiteAuthStyle(String siteId) {
  final id = siteId.toLowerCase();
  if (id.contains('pawchive') || id.contains('pawarchive')) {
    return PtiloSiteAuthStyle.pawchive;
  }
  if (id.startsWith('e621') ||
      id.startsWith('e926') ||
      id.contains('danbooru') ||
      id.contains('aibooru')) {
    return PtiloSiteAuthStyle.loginApiKey;
  }
  if (id.contains('gelbooru') ||
      id.contains('rule34') ||
      id.contains('realbooru') ||
      id.contains('safebooru')) {
    return PtiloSiteAuthStyle.apiKeyUserId;
  }
  return PtiloSiteAuthStyle.cookieOnly;
}

/// Site login (aligned with Prisma `E621AuthDialog`): verify, then store in keychain.
Future<void> showPtiloSiteLoginDialog(
  BuildContext context, {
  required String siteId,
  required String siteName,
  required PtiloWorkspaceController controller,
  required PtiloSettingsStore settingsStore,
}) {
  if (ptiloSiteAuthStyle(siteId) == PtiloSiteAuthStyle.pawchive) {
    return showPtiloPawchiveAccountDialog(
      context,
      settingsStore: settingsStore,
    );
  }
  return showPtiloSiteApiDialog(
    context,
    siteId: siteId,
    siteName: siteName,
    controller: controller,
  );
}

Future<void> showPtiloSiteApiDialog(
  BuildContext context, {
  required String siteId,
  required String siteName,
  required PtiloWorkspaceController controller,
}) {
  return showVenireOverlay<void>(
    context: context,
    builder: (context) => _PtiloSiteLoginBody(
      siteId: siteId,
      siteName: siteName,
      controller: controller,
    ),
  );
}

class _PtiloSiteLoginBody extends StatefulWidget {
  const _PtiloSiteLoginBody({
    required this.siteId,
    required this.siteName,
    required this.controller,
  });

  final String siteId;
  final String siteName;
  final PtiloWorkspaceController controller;

  @override
  State<_PtiloSiteLoginBody> createState() => _PtiloSiteLoginBodyState();
}

class _PtiloSiteLoginBodyState extends State<_PtiloSiteLoginBody> {
  final _login = TextEditingController();
  final _key = TextEditingController();
  final _uid = TextEditingController();
  final _cookie = TextEditingController();
  bool _busy = false;
  bool _ok = false;
  String? _status;

  PtiloSiteAuthStyle get _style => ptiloSiteAuthStyle(widget.siteId);

  @override
  void initState() {
    super.initState();
    widget.controller.siteCredentialVault.read(widget.siteId).then((v) {
      if (!mounted) return;
      _login.text = v['username'] ?? '';
      _key.text = v['apiKey'] ?? '';
      _uid.text = v['userId'] ?? '';
      _cookie.text = v['cookie'] ?? '';
    });
  }

  @override
  void dispose() {
    for (final c in [_login, _key, _uid, _cookie]) {
      c.dispose();
    }
    super.dispose();
  }

  Future<void> _verifyAndSave() async {
    final l = _login.text.trim(), k = _key.text.trim(), u = _uid.text.trim();
    final ck = _cookie.text.trim();
    final missing = switch (_style) {
      PtiloSiteAuthStyle.loginApiKey => l.isEmpty || k.isEmpty,
      PtiloSiteAuthStyle.apiKeyUserId => k.isEmpty || u.isEmpty,
      _ => ck.isEmpty,
    };
    if (missing) {
      setState(() {
        _ok = false;
        _status = ptiloL10n(context, '请填写必填项', 'Fill in the required fields');
      });
      return;
    }
    setState(() => (_busy = true, _status = null));
    final c = widget.controller;
    final engine = ptiloCredentialVerificationEngine(widget.siteId);
    final creds = c.sourceRegistry.credentialsFor(widget.siteId);
    final source = c.sourceRegistry.byId(widget.siteId);
    final base = creds.customBaseUrl.trim().isNotEmpty
        ? creds.customBaseUrl.trim()
        : source?.descriptor.baseUrl;
    try {
      if (_style == PtiloSiteAuthStyle.cookieOnly &&
          PtiloQjsSiteBridge.supports(widget.siteId, 'getFavorites') &&
          PtiloQjsSiteBridge.canHandle(widget.siteId)) {
        await VenireQjsSitePluginRegistry.instance.invokeSite(
          sourceId: widget.siteId,
          fnPath: 'getFavorites',
          args: <String, Object?>{
            if (base != null && base.isNotEmpty) 'baseUrl': base,
            'type': 'artist',
            'cookie': ck,
          },
          taskGroupKey: 'ptilo_auth_verify:${widget.siteId}',
        );
      } else if (engine != null) {
        await c.client.searchExternalSiteRust(
          engine: engine,
          sourceId: widget.siteId,
          baseUrl: base,
          limit: 1,
          login: l,
          apiKey: k,
          userId: u,
          cookie: ck,
        );
      } else if (PtiloQjsSiteBridge.canHandle(widget.siteId)) {
        await PtiloQjsSiteBridge.searchOrPopular(
          sourceRegistry: c.sourceRegistry,
          sourceId: widget.siteId,
          credentials: SourceSiteCredentials(
            username: l,
            apiKey: k,
            userId: u,
            cookie: ck,
            customBaseUrl: creds.customBaseUrl,
          ),
          page: 1,
          query: '',
          sort: 'date_desc',
          ratings: const [],
          baseUrl: base,
        );
      } else if (ptiloOfficialLoginUrl(widget.siteId, baseUrl: base) != null) {
        throw StateError('Backend unavailable');
      }
      if (!mounted) return;
      await c.siteCredentialVault.save(
        widget.siteId,
        username: l,
        apiKey: k,
        userId: u,
        cookie: ck,
      );
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _busy = false;
        _ok = false;
        _status = siteStrings(context).keyError;
      });
      return;
    }
    if (!mounted) return;
    setState(() {
      _busy = false;
      _ok = true;
      _status = siteStrings(context).keySaved;
    });
    await Future<void>.delayed(const Duration(milliseconds: 650));
    if (mounted) Navigator.of(context).pop();
  }

  Future<void> _logout() async {
    await widget.controller.siteCredentialVault.clear(widget.siteId);
    if (mounted) Navigator.of(context).pop();
  }

  Widget _field(TextEditingController c, String label, {bool secret = false}) =>
      Padding(
        padding: const EdgeInsets.only(bottom: 10),
        child: TextField(
          controller: c,
          obscureText: secret,
          maxLines: secret ? 1 : null,
          decoration: InputDecoration(isDense: true, labelText: label),
        ),
      );

  @override
  Widget build(BuildContext context) {
    final cookieOptional = _style != PtiloSiteAuthStyle.cookieOnly;
    final creds = widget.controller.sourceRegistry.credentialsFor(widget.siteId);
    final source = widget.controller.sourceRegistry.byId(widget.siteId);
    final base = creds.customBaseUrl.trim().isNotEmpty
        ? creds.customBaseUrl.trim()
        : source?.descriptor.baseUrl;
    final loginUrl = ptiloOfficialLoginUrl(widget.siteId, baseUrl: base);
    final authHint = ptiloSiteAuthHint(widget.siteId);
    return PtiloExpressiveDialogShell(
      key: const ValueKey('ptilo_site_login_dialog'),
      title: ptiloL10n(
        context,
        '登录 ${widget.siteName}',
        'Log in to ${widget.siteName}',
      ),
      maxWidth: 460,
      footer: Wrap(
        alignment: WrapAlignment.end,
        children: [
          TextButton(
            key: const ValueKey('ptilo_site_login_logout'),
            onPressed: _busy ? null : _logout,
            child: Text(ptiloL10n(context, '退出登录', 'Log out')),
          ),
          TextButton(
            onPressed: () => Navigator.of(context).pop(),
            child: Text(ptiloL10n(context, '取消', 'Cancel')),
          ),
          const SizedBox(width: 8),
          FilledButton(
            key: const ValueKey('ptilo_site_login_submit'),
            onPressed: _busy ? null : _verifyAndSave,
            child: _busy
                ? const SizedBox.square(
                    dimension: 18,
                    child: LoadingIndicatorM3E(),
                  )
                : Text(ptiloL10n(context, '验证并保存', 'Verify & Save')),
          ),
        ],
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (authHint != null)
            Padding(
              padding: const EdgeInsets.only(bottom: 10),
              child: Text(
                authHint,
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                  color: Theme.of(context).colorScheme.onSurfaceVariant,
                ),
              ),
            ),
          if (loginUrl != null)
            TextButton.icon(
              key: const ValueKey('ptilo_site_official_login'),
              onPressed: _busy
                  ? null
                  : () => widget.controller.openExternalUrl(loginUrl),
              icon: const Icon(Icons.open_in_new),
              label: Text(siteStrings(context).login),
            ),
          if (_style == PtiloSiteAuthStyle.loginApiKey) ...[
            _field(_login, ptiloL10n(context, '用户名', 'Username')),
            _field(_key, 'API Key', secret: true),
          ],
          if (_style == PtiloSiteAuthStyle.apiKeyUserId) ...[
            _field(_key, 'API Key', secret: true),
            _field(_uid, 'User ID'),
          ],
          _field(
            _cookie,
            cookieOptional
                ? ptiloL10n(context, 'Cookie（可选，过盾用）', 'Cookie (optional)')
                : 'Cookie',
            secret: true,
          ),
          if (_status != null)
            Text(
              _status!,
              style: TextStyle(
                color: _ok ? Colors.green : Theme.of(context).colorScheme.error,
              ),
            ),
        ],
      ),
    );
  }
}
