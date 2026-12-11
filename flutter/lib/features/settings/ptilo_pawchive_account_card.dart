import 'package:flutter/material.dart';
import 'package:module_prisma/module_prisma.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_controller.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// Pawchive account entry: cookie or password login, import and push favorites.
class PtiloPawchiveAccountCard extends StatefulWidget {
  const PtiloPawchiveAccountCard({
    super.key,
    required this.settingsStore,
    this.controller,
  });

  final PtiloSettingsStore settingsStore;

  /// Injected in tests; production creates one with the platform secure store.
  final PtiloPawchiveAccountController? controller;

  @override
  State<PtiloPawchiveAccountCard> createState() =>
      _PtiloPawchiveAccountCardState();
}

class _PtiloPawchiveAccountCardState extends State<PtiloPawchiveAccountCard> {
  late final PtiloPawchiveAccountController _c =
      widget.controller ??
      PtiloPawchiveAccountController(settingsStore: widget.settingsStore);
  final _user = TextEditingController();
  final _secret = TextEditingController();
  bool _cookieMode = true;
  String? _status;

  @override
  void initState() {
    super.initState();
    _c.restore();
  }

  @override
  void dispose() {
    _user.dispose();
    _secret.dispose();
    if (widget.controller == null) _c.dispose();
    super.dispose();
  }

  String _error(PawchiveAccountError e) {
    final t = context.t.ptilo;
    return switch (e) {
      PawchiveAccountError.emptyInput => t.pawchive_err_empty,
      PawchiveAccountError.invalidCredentials => t.pawchive_err_credentials,
      PawchiveAccountError.sessionExpired => t.pawchive_err_expired,
      PawchiveAccountError.server => t.pawchive_err_server,
      PawchiveAccountError.network => t.pawchive_err_network,
    };
  }

  Future<void> _act(Future<bool> Function() f, String Function() ok) async {
    final success = await f();
    if (!mounted) return;
    setState(
      () => _status = success
          ? ok()
          : (_c.lastError == null ? null : _error(_c.lastError!)),
    );
  }

  @override
  Widget build(BuildContext context) {
    final t = context.t.ptilo;
    return ListenableBuilder(
      listenable: _c,
      builder: (context, _) => M3ECard(
        key: const ValueKey('ptilo_pawchive_account_card'),
        variant: M3ECardVariant.filled,
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(
              t.pawchive_account_title,
              style: Theme.of(context).textTheme.titleMedium,
            ),
            const SizedBox(height: 4),
            Text(
              _c.loggedIn
                  ? t.pawchive_logged_in(
                      user: _c.username,
                      count: _c.creatorHandles.length,
                    )
                  : t.pawchive_logged_out,
            ),
            const SizedBox(height: 12),
            if (!_c.loggedIn) ..._loginFields(t) else ..._actions(t),
            if (_c.busy) ...[
              const SizedBox(height: 8),
              const M3EProgressIndicator.linear(),
            ],
            if (_status != null) ...[
              const SizedBox(height: 8),
              Text(_status!, key: const ValueKey('ptilo_pawchive_status')),
            ],
          ],
        ),
      ),
    );
  }

  List<Widget> _loginFields(dynamic t) => [
    ConnectedButtonGroup.singleSelect<bool>(
      equalWidth: true,
      size: ConnectedButtonSize.s,
      selected: _cookieMode,
      options: [
        ConnectedButtonOption<bool>(
          value: true,
          label: Text(t.pawchive_mode_cookie as String),
        ),
        ConnectedButtonOption<bool>(
          value: false,
          label: Text(t.pawchive_mode_password as String),
        ),
      ],
      onChanged: (next) => setState(() => _cookieMode = next),
    ),
    const SizedBox(height: 8),
    TextField(
      key: const ValueKey('ptilo_pawchive_user'),
      controller: _user,
      decoration: InputDecoration(labelText: t.pawchive_username),
    ),
    const SizedBox(height: 8),
    TextField(
      key: const ValueKey('ptilo_pawchive_secret'),
      controller: _secret,
      obscureText: true,
      decoration: InputDecoration(
        labelText: _cookieMode ? t.pawchive_cookie : t.pawchive_password,
      ),
    ),
    const SizedBox(height: 8),
    FilledButton(
      key: const ValueKey('ptilo_pawchive_login'),
      onPressed: _c.busy
          ? null
          : () => _act(
              () => _cookieMode
                  ? _c.loginWithCookie(_secret.text, user: _user.text)
                  : _c.loginWithPassword(_user.text, _secret.text),
              () {
                _secret.clear();
                return t.pawchive_imported(count: _c.lastImported) as String;
              },
            ),
      child: Text(t.pawchive_login),
    ),
  ];

  List<Widget> _actions(dynamic t) => [
    Wrap(
      spacing: 8,
      runSpacing: 8,
      children: [
        FilledButton.tonalIcon(
          key: const ValueKey('ptilo_pawchive_import'),
          icon: const GlyphIcon(AppGlyphs.download),
          label: Text(t.pawchive_import),
          onPressed: _c.busy
              ? null
              : () => _act(
                  _c.importFavorites,
                  () => t.pawchive_imported(count: _c.lastImported) as String,
                ),
        ),
        FilledButton.tonalIcon(
          key: const ValueKey('ptilo_pawchive_push'),
          icon: const GlyphIcon(AppGlyphs.upload),
          label: Text(t.pawchive_push),
          onPressed: _c.busy
              ? null
              : () => _act(
                  _c.pushFavorites,
                  () => t.pawchive_pushed(count: _c.lastPushed) as String,
                ),
        ),
        TextButton(
          key: const ValueKey('ptilo_pawchive_logout'),
          onPressed: _c.busy
              ? null
              : () async {
                  await _c.logout();
                  if (mounted) setState(() => _status = null);
                },
          child: Text(t.pawchive_logout),
        ),
      ],
    ),
  ];
}
