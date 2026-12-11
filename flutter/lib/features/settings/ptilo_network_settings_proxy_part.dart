part of 'ptilo_network_settings_pane.dart';

extension _PtiloNetworkSettingsProxyPart on _PtiloNetworkSettingsPaneState {
  Widget _buildProxyAndBooruSection(
    BuildContext context, {
    required String imageHostMode,
    required String proxyType,
    required int enabledBooruCount,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final store = widget.settingsStore;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        KeyedSubtree(
          key: _secProxyDiagKey,
          child: PtiloSegmentedTile(
            index: 0,
            count: 1,
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                if (imageHostMode == 'CUSTOM') ...[
                  TextField(
                    key: const ValueKey('net_custom_image_host'),
                    controller: _customHostCtrl,
                    onSubmitted: (v) =>
                        store.setValue('network.customImageHost', v.trim()),
                    onChanged: (v) =>
                        store.setValue('network.customImageHost', v.trim()),
                    decoration: InputDecoration(
                      labelText: t
                          .ptilo
                          .custom_image_reverse_proxy_prefix_customimagehost,
                      hintText: t.ptilo.e_g_i_pixiv_re,
                      border: OutlineInputBorder(
                        borderRadius: BorderRadius.circular(16),
                      ),
                    ),
                  ),
                  const SizedBox(height: 10),
                ],
                TextField(
                  key: const ValueKey('net_app_api_proxy'),
                  controller: _appApiProxyCtrl,
                  onChanged: (v) {
                    store.setValue('network.appApiProxy', v.trim());
                    if (_appApiProxyError != null) {
                      _setProxyError(() => _appApiProxyError = null);
                    }
                  },
                  onSubmitted: (v) =>
                      _validateProxyUrl(v, (err) => _appApiProxyError = err),
                  onEditingComplete: () => _validateProxyUrl(
                    _appApiProxyCtrl.text,
                    (err) => _appApiProxyError = err,
                  ),
                  decoration: InputDecoration(
                    labelText: t.ptilo.app_api_custom_proxy_pxveapi_appapiproxy,
                    errorText: _appApiProxyError,
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(16),
                    ),
                  ),
                ),
                const SizedBox(height: 10),
                TextField(
                  key: const ValueKey('net_github_proxy'),
                  controller: _githubProxyCtrl,
                  onChanged: (v) {
                    store.setValue('network.githubProxy', v.trim());
                    if (_githubProxyError != null) {
                      _setProxyError(() => _githubProxyError = null);
                    }
                  },
                  onSubmitted: (v) =>
                      _validateProxyUrl(v, (err) => _githubProxyError = err),
                  onEditingComplete: () => _validateProxyUrl(
                    _githubProxyCtrl.text,
                    (err) => _githubProxyError = err,
                  ),
                  decoration: InputDecoration(
                    labelText:
                        t.ptilo.github_asset_accelerator_prefix_githubproxy,
                    errorText: _githubProxyError,
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(16),
                    ),
                  ),
                ),
                const SizedBox(height: 12),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    for (final pt in _PtiloNetworkSettingsPaneState._proxyTypes)
                      VenireAnimatedPill(
                        key: ValueKey('net_proxy_type_${pt.$1}'),
                        label: pt.$2,
                        selected: proxyType == pt.$1,
                        onTap: () async {
                          await store.setValue(
                            'network.desktopProxyType',
                            pt.$1,
                          );
                          if (pt.$1 == 'HTTP' || pt.$1 == 'SOCKS5') {
                            final host = _proxyHostCtrl.text.trim();
                            if (host.isNotEmpty) {
                              await store.setValue(
                                'network.desktopProxyHost',
                                host,
                              );
                            }
                            final port = int.tryParse(
                              _proxyPortCtrl.text.trim(),
                            );
                            if (port != null) {
                              await store.setValue(
                                'network.desktopProxyPort',
                                port.clamp(1, 65535),
                              );
                            }
                          }
                        },
                      ),
                  ],
                ),
                if (proxyType == 'HTTP' || proxyType == 'SOCKS5') ...[
                  const SizedBox(height: 10),
                  Row(
                    children: [
                      Expanded(
                        flex: 2,
                        child: TextField(
                          key: const ValueKey('net_proxy_host'),
                          controller: _proxyHostCtrl,
                          onSubmitted: (v) {
                            final host = v.trim();
                            store.setValue('network.desktopProxyHost', host);
                            final schemePrefix = proxyType == 'SOCKS5'
                                ? 'socks5'
                                : 'http';
                            final port = _proxyPortCtrl.text.trim().isEmpty
                                ? '7890'
                                : _proxyPortCtrl.text.trim();
                            _validateProxyUrl(
                              host.isEmpty
                                  ? ''
                                  : '$schemePrefix://$host:$port',
                              (err) => _desktopProxyError = err,
                            );
                          },
                          onChanged: (v) {
                            store.setValue(
                              'network.desktopProxyHost',
                              v.trim(),
                            );
                            if (_desktopProxyError != null) {
                              _setProxyError(() => _desktopProxyError = null);
                            }
                          },
                          decoration: InputDecoration(
                            labelText: t.ptilo.proxy_host_host,
                            errorText: _desktopProxyError,
                            border: OutlineInputBorder(
                              borderRadius: BorderRadius.circular(16),
                            ),
                          ),
                        ),
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: TextField(
                          key: const ValueKey('net_proxy_port'),
                          controller: _proxyPortCtrl,
                          keyboardType: TextInputType.number,
                          onSubmitted: (raw) {
                            final port = int.tryParse(raw.trim());
                            if (port != null) {
                              store.setValue(
                                'network.desktopProxyPort',
                                port.clamp(1, 65535),
                              );
                            }
                          },
                          onChanged: (raw) {
                            final port = int.tryParse(raw.trim());
                            if (port != null) {
                              store.setValue(
                                'network.desktopProxyPort',
                                port.clamp(1, 65535),
                              );
                            }
                          },
                          decoration: InputDecoration(
                            labelText: t.ptilo.port_port,
                            border: OutlineInputBorder(
                              borderRadius: BorderRadius.circular(16),
                            ),
                          ),
                        ),
                      ),
                    ],
                  ),
                ],
              ],
            ),
          ),
        ),
        if (widget.onOpenBooruSources != null) ...[
          const SizedBox(height: 14),
          PtiloSegmentedTile(
            key: const ValueKey('net_open_booru_shortcut'),
            index: 0,
            count: 2,
            onTap: widget.onOpenBooruSources,
            child: Row(
              children: [
                GlyphIcon(
                  AppGlyphs.globe,
                  size: 22,
                  color: scheme.onSurfaceVariant,
                ),
                const SizedBox(width: 16),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        t
                            .ptilo
                            .multi_source_site_accounts_independent_network_config,
                        style: textTheme.bodyLarge?.copyWith(
                          fontWeight: FontWeight.w500,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        t.ptilo
                            .enabledboorucount_sites_enabled_independent_proxy_direct(
                              ph1: enabledBooruCount,
                            ),
                        style: textTheme.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          PtiloSegmentedTile(
            key: const ValueKey('net_open_booru_diag_downloads'),
            index: 1,
            count: 2,
            onTap: () => showPtiloBooruDiagnosticsAndDownloadsSheet(
              context,
              client: widget.controller.client,
            ),
            child: Row(
              children: [
                GlyphIcon(
                  AppGlyphs.networkCheck,
                  size: 22,
                  color: scheme.onSurfaceVariant,
                ),
                const SizedBox(width: 16),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        ptiloL10n(
                          context,
                          'Booru 站点连通诊断 & 断点下载队列',
                          'Booru Diagnostics & Resumable Downloads',
                        ),
                        style: textTheme.bodyLarge?.copyWith(
                          fontWeight: FontWeight.w500,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        ptiloL10n(
                          context,
                          '检测站点可达性、校验账号凭据并管理 Booru Range 断点续传任务',
                          'Check site reachability, verify credentials, and manage Range downloads',
                        ),
                        style: textTheme.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ],
      ],
    );
  }
}
