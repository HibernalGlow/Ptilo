part of 'ptilo_sync_settings_pane.dart';

final _zhSync = sync.AppLocale.zhCn.buildSync();
final _enSync = sync.AppLocale.enUs.buildSync();

extension _SyncLogin on _PtiloSyncSettingsPaneState {
  sync.Translations get _labels =>
      Localizations.localeOf(context).languageCode == 'zh' ? _zhSync : _enSync;
  bool get _reuseDav =>
      _hasWebDavPass &&
      _webDavUrlCtrl.text.trim() == _savedUrl &&
      _webDavUserCtrl.text.trim() == _savedUser;
  String get _repo => _githubRepoCtrl.text.trim().isEmpty
      ? 'ptilo-sync-backup'
      : _githubRepoCtrl.text.trim();
  Map<String, Object?> get _draft => {
    'provider': _provider,
    if (_provider == 'WEBDAV') ...{
      'webDavUrl': _webDavUrlCtrl.text.trim(),
      'webDavUsername': _webDavUserCtrl.text.trim(),
      'webDavRemotePath': _webDavPathCtrl.text.trim().isEmpty
          ? '/Ptilo/ptilo-sync.json'
          : _webDavPathCtrl.text.trim(),
      if (_webDavPassCtrl.text.isNotEmpty)
        'webDavPassword': _webDavPassCtrl.text,
    },
    if (_provider == 'GITHUB') ...{
      'githubRepo': _repo,
      'githubBranch': _githubBranchCtrl.text.trim().isEmpty
          ? 'main'
          : _githubBranchCtrl.text.trim(),
      'githubFilePath': _githubPathCtrl.text.trim().isEmpty
          ? 'ptilo-sync.json'
          : _githubPathCtrl.text.trim(),
      'githubUseCli': _useCli,
      'githubUseVault':
          !_useCli && (_useVault || _githubTokenCtrl.text.trim().isNotEmpty),
    },
  };

  Future<String?> _token() async {
    if (_provider != 'GITHUB' || _useCli) return null;
    if (_githubTokenCtrl.text.trim().isNotEmpty)
      return _githubTokenCtrl.text.trim();
    return widget.controller.cloudToken(_draft);
  }

  String _message(String s) {
    if (s.contains('TrafficRateExhausted')) return _labels.quota;
    if (s.contains('private repository required')) return _labels.privateOnly;
    if (s.contains('GitHub') && RegExp('401|403|404').hasMatch(s))
      return _labels.denied;
    return s;
  }

  Future<String> _verifyAndSave({bool test = true}) async {
    if (_form.currentState?.validate() == false)
      throw FormatException(_labels.failed);
    final draft = _draft;
    final token = await _token();
    final client = widget.controller.client;
    String message = '';
    if (test || !_matchesSaved) {
      final result = await client.testSyncConnection(
        draft: draft,
        githubToken: token,
      );
      if (!result.ok) throw FormatException(result.message);
      if (!mounted) return '';
      message = _provider == 'GITHUB'
          ? _labels.verified
          : '${result.message}\n${_labels.readOnly}';
    }
    if (!mounted) return '';
    final vault = widget.controller.syncVault;
    const key = PtiloWorkspaceSyncActions.tokenKey;
    final replace =
        _provider == 'GITHUB' &&
        !_useCli &&
        _githubTokenCtrl.text.trim().isNotEmpty;
    final old = replace ? await vault.read(key) : null;
    if (replace) await vault.write(key, token!);
    try {
      await _persistConfig(login: draft);
    } catch (_) {
      if (replace) {
        if (old == null) {
          await vault.delete(key);
        } else {
          await vault.write(key, old);
        }
      }
      rethrow;
    }
    if (!mounted) return '';
    _updateState(() {
      _savedLogin = {..._savedLogin, ...draft}..remove('webDavPassword');
      if (_provider == 'WEBDAV') {
        _savedUrl = _webDavUrlCtrl.text.trim();
        _savedUser = _webDavUserCtrl.text.trim();
        _webDavPassCtrl.clear();
      } else {
        _useVault = draft['githubUseVault'] == true;
        _hasGithubToken = _hasGithubToken || _useVault;
        _githubTokenCtrl.clear();
      }
    });
    return message;
  }

  bool get _matchesSaved =>
      _githubTokenCtrl.text.isEmpty &&
      _webDavPassCtrl.text.isEmpty &&
      _draft.entries.every((entry) => _savedLogin[entry.key] == entry.value);

  Widget _loginFields() => AbsorbPointer(
    absorbing: _busy,
    child: Form(
      key: _form,
      autovalidateMode: AutovalidateMode.onUnfocus,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (_provider == 'WEBDAV') ...[
            VenireWebDavForm(
              url: _webDavUrlCtrl,
              user: _webDavUserCtrl,
              password: _webDavPassCtrl,
              saved: _reuseDav,
              urlLabel: _labels.address,
              userLabel: t.ptilo.username,
              passwordLabel: t.ptilo.password_app_password,
              savedLabel: _labels.saved,
              invalidUrl: _labels.invalid,
              requiredValue: _labels.requiredField,
              show: _labels.show,
              hide: _labels.hide,
              onTargetChanged: () =>
                  _updateState(() => _webDavPassCtrl.clear()),
              onSubmit: _submit,
              httpWarning: t
                  .ptilo
                  .a_plaintext_http_address_was_detected_credentials_could_leak_https_is_strongly_recommended,
            ),
            const SizedBox(height: 10),
            TextField(
              key: const ValueKey('sync_webdav_path'),
              controller: _webDavPathCtrl,
              decoration: InputDecoration(labelText: t.ptilo.remote_file_path),
            ),
          ] else ...[
            if (Platform.isMacOS) ...[
              Text(
                _labels.cli,
                style: Theme.of(context).textTheme.labelLarge,
              ),
              const SizedBox(height: 8),
              ConnectedButtonGroup.singleSelect<bool>(
                size: ConnectedButtonSize.s,
                selected: _useCli,
                options: [
                  ConnectedButtonOption(
                    value: false,
                    label: Text(
                      _labels.cliModeBuiltin,
                      key: const ValueKey('sync_github_mode_builtin'),
                    ),
                  ),
                  ConnectedButtonOption(
                    value: true,
                    label: Text(
                      _labels.cliModeHost,
                      key: const ValueKey('sync_github_mode_host_cli'),
                    ),
                  ),
                ],
                onChanged: (useCli) {
                  if (_busy || useCli == _useCli) return;
                  _updateState(() {
                    _useCli = useCli;
                    _githubTokenCtrl.clear();
                  });
                  if (!useCli && !_hasGithubToken) {
                    unawaited(() async {
                      final savedToken = await widget.controller.syncVault.read(
                        PtiloWorkspaceSyncActions.tokenKey,
                      );
                      if (!mounted || _useCli) return;
                      if (savedToken != null && savedToken.isNotEmpty) {
                        _updateState(() {
                          _useVault = true;
                          _hasGithubToken = true;
                        });
                      }
                    }());
                  }
                },
              ),
              const SizedBox(height: 6),
              Text(
                _useCli ? _labels.cliModeHostHelp : _labels.cliModeBuiltinHelp,
                key: const ValueKey('sync_github_mode_help'),
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                  color: Theme.of(context).colorScheme.onSurfaceVariant,
                ),
              ),
              const SizedBox(height: 10),
            ],
            if (!_useCli) ...[
              Text(_labels.githubHelp),
              TextButton.icon(
                key: const ValueKey('sync_github_open_token'),
                icon: const Icon(Icons.open_in_new),
                onPressed: () => widget.controller.openExternalUrl(
                  'https://github.com/settings/personal-access-tokens/new?name=Ptilo%20Backup&contents=write',
                ),
                label: Text(_labels.createToken),
              ),
              VenireSecretField(
                fieldKey: const ValueKey('sync_github_token'),
                controller: _githubTokenCtrl,
                label: _labels.token,
                saved: _hasGithubToken,
                savedLabel: _labels.saved,
                show: _labels.show,
                hide: _labels.hide,
                validator: (v) => !_hasGithubToken && (v ?? '').trim().isEmpty
                    ? _labels.requiredField
                    : null,
                onSubmit: _submit,
              ),
            ],
            const SizedBox(height: 10),
            TextField(
              key: const ValueKey('sync_github_repo'),
              controller: _githubRepoCtrl,
              decoration: InputDecoration(
                labelText: _labels.repo,
                hintText: 'ptilo-sync-backup',
              ),
            ),
            const SizedBox(height: 10),
            TextField(
              key: const ValueKey('sync_github_branch'),
              controller: _githubBranchCtrl,
              decoration: InputDecoration(labelText: t.ptilo.branch),
            ),
            const SizedBox(height: 10),
            TextField(
              key: const ValueKey('sync_github_path'),
              controller: _githubPathCtrl,
              decoration: InputDecoration(labelText: t.ptilo.sync_file_path),
            ),
            if (!_useCli) ...[
              const SizedBox(height: 10),
              Text(
                _labels.createHelp,
                style: Theme.of(context).textTheme.bodySmall,
              ),
              FilledButton.tonal(
                key: const ValueKey('sync_github_create_repo_btn'),
                onPressed: _busy ? null : _handleCreateGithubRepo,
                child: Text(t.ptilo.create_default_private_repo),
              ),
            ],
          ],
        ],
      ),
    ),
  );
  void _submit() {
    if (!_busy) unawaited(_handleTestConnection());
  }
}
