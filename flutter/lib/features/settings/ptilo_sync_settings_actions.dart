part of 'ptilo_sync_settings_pane.dart';

extension _PtiloSyncSettingsActions on _PtiloSyncSettingsPaneState {
  void _refreshReactionScopeIfMounted() {
    if (!mounted) return;
    final store = PtiloReactionScope.maybeOf(context);
    if (store != null) unawaited(store.hydrate());
  }

  Future<void> _handleExportZip() async {
    _updateState(() {
      _busy = true;
      _statusMessage = t.ptilo.packaging_export_zip;
      _statusIsError = false;
    });
    try {
      await _persistConfig();
      final res = await widget.controller.client.exportBackupZip();
      if (!mounted) return;
      _updateState(() {
        _statusMessage = t.ptilo
            .zip_backup_exported_with_res_widgetboardcount_widget_panels_res_path(
              ph1: res.widgetBoardCount,
              ph2: res.path,
            );
        _statusIsError = false;
      });
    } catch (e) {
      if (!mounted) return;
      _updateState(() {
        _statusMessage = t.ptilo.export_failed_e(ph1: e);
        _statusIsError = true;
      });
    } finally {
      if (mounted) _updateState(() => _busy = false);
    }
  }

  Future<void> _handleExportWidgetBoards() async {
    _updateState(() {
      _busy = true;
      _statusMessage = t.ptilo.exporting_widget_layout_json;
      _statusIsError = false;
    });
    try {
      final res = await widget.controller.client.exportWidgetBoardsJson(
        destPath: '',
      );
      if (!mounted) return;
      _updateState(() {
        _statusMessage =
            "Exported ${res.widgetBoardCount} widget panel layouts: ${res.path.isNotEmpty ? res.path : 'JSON ready'}";
        _statusIsError = false;
      });
    } catch (e) {
      if (!mounted) return;
      _updateState(() {
        _statusMessage = 'Widget layout export failed: $e';
        _statusIsError = true;
      });
    } finally {
      if (mounted) _updateState(() => _busy = false);
    }
  }

  Future<void> _handleImportZipDialog() async {
    await _showPathDialog(
      title: t.ptilo.restore_data_from_zip,
      label: t.ptilo.full_path_of_the_zip_backup_file,
      confirmLabel: t.ptilo.start_restore,
      onConfirm: (path) async {
        _updateState(() {
          _busy = true;
          _statusMessage = t.ptilo.restoring_settings_and_metadata_from_zip;
          _statusIsError = false;
        });
        try {
          final res = await widget.controller.client.importBackupZip(path);
          await widget.settingsStore.hydrate();
          await widget.controller.refreshLocalStateAfterSync();
          _refreshReactionScopeIfMounted();
          if (!mounted) return;
          _updateState(() {
            _statusMessage = t.ptilo
                .res_message_widget_panels_res_widgetboardcount(
                  ph1: res.message,
                  ph2: res.widgetBoardCount,
                );
            _statusIsError = false;
          });
        } catch (e) {
          if (!mounted) return;
          _updateState(() {
            _statusMessage = t.ptilo.zip_restore_failed_e(ph1: e);
            _statusIsError = true;
          });
        } finally {
          if (mounted) _updateState(() => _busy = false);
        }
      },
    );
  }

  VenireSharedWebDavCredentials? _resolveSharedWebDavAccount(
    BuildContext context,
  ) => resolveSharedWebDavAccount(context);

  Future<void> _applySharedWebDavAccount(
    VenireSharedWebDavCredentials creds,
  ) async {
    _updateState(() {
      _busy = true;
      _statusMessage = t.ptilo
          .importing_the_webdav_account_for_creds_sourcedisplayname(
            ph1: creds.sourceDisplayName,
          );
      _statusIsError = false;
    });
    try {
      _provider = 'WEBDAV';
      _webDavUrlCtrl.text = normalizeSharedWebDavHost(creds.host);
      // 复用账户凭据但强制保留 Ptilo 独立远端路径，防止覆盖 Rossi 同步目录。
      if (_webDavPathCtrl.text.trim().isEmpty) {
        _webDavPathCtrl.text = '/Ptilo/ptilo-sync.json';
      }
      _webDavUserCtrl.text = creds.username.trim();
      _webDavPassCtrl.text = creds.password;
      await _verifyAndSave();
      if (!mounted) return;
      _updateState(() {
        _webDavPassCtrl.clear();
        _statusMessage = t.ptilo
            .reused_the_webdav_account_for_creds_sourcedisplayname_remote_path_webdavpathctrl_text_trim_tap_save_test_or_sync_now(
              ph1: creds.sourceDisplayName,
              ph2: _webDavPathCtrl.text.trim(),
            );
        _statusIsError = false;
      });
    } catch (e) {
      if (!mounted) return;
      _updateState(() {
        _statusMessage = t.ptilo
            .failed_to_reuse_the_creds_sourcedisplayname_webdav_account_e(
              ph1: creds.sourceDisplayName,
              ph2: e,
            );
        _statusIsError = true;
      });
    } finally {
      if (mounted) _updateState(() => _busy = false);
    }
  }

  Future<void> _importJsonPayload(
    String raw, {
    required String sourceLabel,
  }) async {
    _updateState(() {
      _busy = true;
      _statusMessage = t.ptilo.importing_sourcelabel(ph1: sourceLabel);
      _statusIsError = false;
    });
    try {
      final res = await executePtiloJsonImport(
        rawJson: raw,
        sourceLabel: sourceLabel,
        settingsStore: widget.settingsStore,
        controller: widget.controller,
      );
      if (res.ok) await _loadSyncStatus();
      if (!mounted) return;
      _updateState(() {
        _statusMessage = _message(res.message);
        _statusIsError = !res.ok;
      });
    } catch (e) {
      if (!mounted) return;
      _updateState(() {
        _statusMessage = t.ptilo.sourcelabel_import_failed_e(
          ph1: sourceLabel,
          ph2: e,
        );
        _statusIsError = true;
      });
    } finally {
      if (mounted) _updateState(() => _busy = false);
    }
  }

  Future<void> _handleImportJsonFileDialog() async {
    await _showPathDialog(
      title: t.ptilo.import_from_local_json_file,
      label: t.ptilo.ptilo_shaft_settings_json_file_path,
      confirmLabel: t.ptilo.start_import,
      onConfirm: (path) async {
        try {
          final file = File(path);
          if (!await file.exists()) {
            throw FileSystemException(t.ptilo.file_does_not_exist, path);
          }
          final raw = await file.readAsString();
          await _importJsonPayload(raw, sourceLabel: t.ptilo.local_json_file);
        } catch (e) {
          if (!mounted) return;
          _updateState(() {
            _statusMessage = t.ptilo.json_file_import_failed_e(ph1: e);
            _statusIsError = true;
          });
        }
      },
    );
  }

  Future<void> _handleImportWidgetBoardsDialog() async {
    await _showPathDialog(
      title: t.ptilo.restore_widget_layout_json,
      label: t.ptilo.widget_layout_or_full_settings_json_file_path,
      confirmLabel: t.ptilo.start_restore,
      onConfirm: (path) async {
        _updateState(() {
          _busy = true;
          _statusMessage = t.ptilo.restoring_widget_layout;
          _statusIsError = false;
        });
        try {
          final res = await widget.controller.client.importWidgetBoardsJson(
            sourcePath: path,
          );
          await widget.settingsStore.hydrate();
          if (!mounted) return;
          _updateState(() {
            _statusMessage = _message(res.message);
            _statusIsError = false;
          });
        } catch (e) {
          if (!mounted) return;
          _updateState(() {
            _statusMessage = t.ptilo.widget_layout_restore_failed_e(ph1: e);
            _statusIsError = true;
          });
        } finally {
          if (mounted) _updateState(() => _busy = false);
        }
      },
    );
  }

  Future<void> _handleTestConnection() async {
    _setProgress(
      step: 1,
      total: 2,
      message: t.ptilo.saving_and_testing_connection,
    );
    try {
      final message = await _verifyAndSave();
      if (!mounted) return;
      _setProgress(step: 2, total: 2, message: message);
    } catch (e) {
      if (!mounted) return;
      _updateState(() {
        _statusMessage = t.ptilo.connection_test_failed_e(
          ph1: _message(e.toString()),
        );
        _statusIsError = true;
      });
    } finally {
      _clearBusy();
    }
  }

  Future<void> _handleSyncNow() async {
    _setProgress(step: 1, total: 4, message: t.ptilo.running_two_way_sync);
    try {
      await _verifyAndSave(test: false);
      if (!mounted) return;
      _setProgress(step: 2, total: 4, message: t.ptilo.running_two_way_sync);
      await widget.controller.quickReview.pendingPersistence;
      await widget.settingsStore.flushSettingsWrites();
      if (!mounted) return;
      _setProgress(step: 3, total: 4, message: t.ptilo.running_two_way_sync);
      final res = await widget.controller.client.runCloudSyncNow(
        conflictPolicy: _conflictPolicy,
        githubToken: await _token(),
      );
      if (!mounted) return;
      _setProgress(step: 4, total: 4, message: t.ptilo.running_two_way_sync);
      if (res.ok) {
        final dir = res.direction.toUpperCase();
        if (dir == 'PULL' || dir == 'MERGE') {
          await widget.settingsStore.hydrate();
          await widget.controller.refreshLocalStateAfterSync();
          _refreshReactionScopeIfMounted();
        }
        if (res.localDirtyDuringSync) {
          widget.controller.scheduleQuickReviewAutoSync();
        }
        await widget.controller.refreshPendingSyncCount();
      }
      if (!mounted) return;
      _updateState(() {
        _statusMessage = _message(res.message);
        _statusIsError = !res.ok;
        if (res.lastTimestamp > 0) {
          _lastTimestamp = res.lastTimestamp;
          _lastSummary = res.lastSummary;
        }
      });
    } catch (e) {
      if (!mounted) return;
      _updateState(() {
        _statusMessage = t.ptilo.sync_failed_e(ph1: _message(e.toString()));
        _statusIsError = true;
      });
    } finally {
      _clearBusy();
    }
  }

  Future<void> _handleCreateGithubRepo() async {
    _setProgress(
      step: 1,
      total: 2,
      message: t.ptilo.creating_default_private_repo,
    );
    try {
      if (_form.currentState?.validate() == false) return;
      final target = _githubRepoCtrl.text.trim().isEmpty
          ? 'ptilo-sync-backup'
          : _githubRepoCtrl.text.trim();
      final res = await widget.controller.client.createGithubSyncRepo(
        target,
        githubToken: await _token(),
      );
      if (!mounted) return;
      _setProgress(
        step: 2,
        total: 2,
        message: _message(res.message),
        isError: !res.ok,
      );
      _updateState(() {
        if (res.fullName.isNotEmpty) {
          _githubRepoCtrl.text = res.fullName;
        }
      });
      if (res.ok) await _verifyAndSave();
    } catch (e) {
      if (!mounted) return;
      _updateState(() {
        _statusMessage = t.ptilo.private_repo_creation_failed_e(ph1: e);
        _statusIsError = true;
      });
    } finally {
      _clearBusy();
    }
  }

  Future<void> _handleExportJsonText() async {
    final raw = await widget.settingsStore.exportFullJson();
    if (!mounted) return;
    _updateState(() {
      _jsonBackupCtrl.text = raw;
      _statusMessage = t.ptilo
          .full_config_exported_from_the_kotlin_backend_raw_length_chars(
            ph1: raw.length,
          );
      _statusIsError = false;
    });
  }

  Future<void> _handleImportJsonText() async {
    await _importJsonPayload(
      _jsonBackupCtrl.text,
      sourceLabel: t.ptilo.clipboard_json,
    );
  }

  Future<void> _handleImportWidgetsOnlyFromJson() async {
    _updateState(() {
      _busy = true;
      _statusMessage = t.ptilo.extracting_and_restoring_widget_layout_from_json;
      _statusIsError = false;
    });
    try {
      final res = await widget.controller.client.importWidgetBoardsJson(
        rawJson: _jsonBackupCtrl.text,
      );
      await widget.settingsStore.hydrate();
      if (!mounted) return;
      _updateState(() {
        _statusMessage = _message(res.message);
        _statusIsError = false;
      });
    } catch (e) {
      if (!mounted) return;
      _updateState(() {
        _statusMessage = t.ptilo.widget_layout_restore_failed_e(ph1: e);
        _statusIsError = true;
      });
    } finally {
      if (mounted) _updateState(() => _busy = false);
    }
  }
}
