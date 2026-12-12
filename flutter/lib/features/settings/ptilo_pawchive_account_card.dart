import 'package:flutter/material.dart';
import 'package:module_prisma/module_prisma.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_controller.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_strings.dart';

/// Pawchive account entry: cookie or password login, import and push favorites.
class PtiloPawchiveAccountCard extends StatefulWidget {
  const PtiloPawchiveAccountCard({
    super.key,
    required this.settingsStore,
    this.controller,
    this.showTitle = true,
  });

  final PtiloSettingsStore settingsStore;

  /// A host can share its controller with this card.
  final PtiloPawchiveAccountController? controller;
  final bool showTitle;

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

  Future<void> _act(Future<bool> Function() f, String? Function() ok) async {
    if (_c.busy) return;
    setState(() => _status = null);
    final success = await f();
    if (mounted && success) setState(() => _status = ok());
  }

  void _submit() {
    if (_c.busy) return;
    FocusScope.of(context).unfocus();
    final t = context.t.ptilo;
    _act(
      () => _cookieMode
          ? _c.loginWithCookie(_secret.text, user: _user.text)
          : _c.loginWithPassword(_user.text, _secret.text),
      () {
        _secret.clear();
        return t.pawchive_imported(count: _c.lastImported);
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final t = context.t.ptilo;
    return ListenableBuilder(
      listenable: _c,
      builder: (context, _) {
        final error = _c.lastError;
        final failure = error != null
            ? _error(error)
            : (_c.localFailure ? t.failed : null);
        return M3ECard(
          key: const ValueKey('ptilo_pawchive_account_card'),
          variant: M3ECardVariant.filled,
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (widget.showTitle) ...[
                Text(
                  t.pawchive_account_title,
                  style: Theme.of(context).textTheme.titleMedium,
                ),
                const SizedBox(height: 4),
              ],
              Semantics(
                liveRegion: true,
                child: Text(
                  _c.loggedIn
                      ? t.pawchive_logged_in(
                          user: _c.username,
                          count: _c.creatorHandles.length,
                        )
                      : (_c.busy ? t.loading : t.pawchive_logged_out),
                  key: const ValueKey('ptilo_pawchive_account_state'),
                ),
              ),
              const SizedBox(height: 12),
              if (!_c.loggedIn) ..._loginFields(t) else ..._actions(t),
              if (_c.busy) ...[
                const SizedBox(height: 8),
                const M3EProgressIndicator.linear(),
              ],
              if (failure != null || _status != null) ...[
                const SizedBox(height: 8),
                Semantics(
                  liveRegion: true,
                  child: Text(
                    failure ?? _status!,
                    key: const ValueKey('ptilo_pawchive_status'),
                    style: failure == null
                        ? null
                        : TextStyle(color: Theme.of(context).colorScheme.error),
                  ),
                ),
              ],
            ],
          ),
        );
      },
    );
  }

  List<Widget> _loginFields(Translations$ptilo$zh_CN t) => [
    ConnectedButtonGroup.singleSelect<bool>(
      equalWidth: true,
      size: ConnectedButtonSize.s,
      selected: _cookieMode,
      options: [
        ConnectedButtonOption<bool>(
          value: true,
          label: Text(t.pawchive_mode_cookie),
          enabled: !_c.busy,
        ),
        ConnectedButtonOption<bool>(
          value: false,
          label: Text(t.pawchive_mode_password),
          enabled: !_c.busy,
        ),
      ],
      onChanged: (next) {
        if (next == _cookieMode) return;
        _secret.clear();
        setState(() => _cookieMode = next);
      },
    ),
    const SizedBox(height: 8),
    TextField(
      key: const ValueKey('ptilo_pawchive_user'),
      controller: _user,
      enabled: !_c.busy,
      textInputAction: TextInputAction.next,
      decoration: InputDecoration(labelText: t.pawchive_username),
    ),
    const SizedBox(height: 8),
    TextField(
      key: const ValueKey('ptilo_pawchive_secret'),
      controller: _secret,
      enabled: !_c.busy,
      obscureText: true,
      autocorrect: false,
      enableSuggestions: false,
      textInputAction: TextInputAction.done,
      onSubmitted: (_) => _submit(),
      decoration: InputDecoration(
        labelText: _cookieMode ? t.pawchive_cookie : t.pawchive_password,
      ),
    ),
    const SizedBox(height: 8),
    FilledButton(
      key: const ValueKey('ptilo_pawchive_login'),
      onPressed: _c.busy ? null : _submit,
      child: Text(t.pawchive_login),
    ),
  ];

  String _workImportMessage() {
    final result = _c.lastWorkImport!;
    final strings = context.pawchiveStrings;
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

  List<Widget> _actions(Translations$ptilo$zh_CN t) => [
    Wrap(
      spacing: 8,
      runSpacing: 8,
      children: [
        FilledButton.tonalIcon(
          key: const ValueKey('ptilo_pawchive_import'),
          icon: const GlyphIcon(AppGlyphs.download),
          label: Text(context.pawchiveStrings.importCreators),
          onPressed: _c.busy
              ? null
              : () => _act(
                  _c.importFavorites,
                  () => t.pawchive_imported(count: _c.lastImported),
                ),
        ),
        FilledButton.tonalIcon(
          key: const ValueKey('ptilo_pawchive_import_works'),
          icon: const GlyphIcon(AppGlyphs.bookmark),
          label: Text(context.pawchiveStrings.importWorks),
          onPressed: _c.busy
              ? null
              : () => _act(_c.importWorkFavorites, _workImportMessage),
        ),
        FilledButton.tonalIcon(
          key: const ValueKey('ptilo_pawchive_push'),
          icon: const GlyphIcon(AppGlyphs.upload),
          label: Text(context.pawchiveStrings.pushCreators),
          onPressed: _c.busy
              ? null
              : () => _act(
                  _c.pushFavorites,
                  () => t.pawchive_pushed(count: _c.lastPushed),
                ),
        ),
        TextButton(
          key: const ValueKey('ptilo_pawchive_logout'),
          onPressed: _c.busy ? null : () => _act(_c.logout, () => null),
          child: Text(t.pawchive_logout),
        ),
      ],
    ),
  ];
}
