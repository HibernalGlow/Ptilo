part of 'ptilo_direct_test_pane.dart';

extension _PtiloDirectTestRunner on _PtiloDirectTestPaneState {
  Future<void> _runAutoTuneTest() async {
    if (_running || _invalidIllustId) return;
    final illustId = int.tryParse(_illustCtrl.text.trim());
    _updateState(() {
      _running = true;
      _hasRunOnce = true;
      _logCopied = false;
      _bestImageHostMode = null;
      _overallTitle = t.ptilo.testing;
      _overallSubtitle = ptiloL10n(
        context,
        '正在通过 Rust 直连自动调优引擎探测 ECH / Origin No-SNI / 标准直连档位…',
        'Probing ECH / Origin No-SNI / Standard tiers via Rust AutoTuner…',
      );
      _targets = const [];
      _rawLog = '';
    });

    final reports = <_DirectTargetReportView>[];
    final logBuf = StringBuffer();

    try {
      if (widget.controller.isLiveBackend) {
        final report = await widget.controller.client.autoTuneDirectRust(
          includeImageProbe: !_skipImage,
          bypassProxy: _bypassProxy,
        );
        if (!mounted) return;
        final tuner = report['tuner'];
        if (tuner is Map<String, Object?>) {
          _tunerStats = tuner;
        }
        final probes = (report['probes'] as List<Object?>? ?? const [])
            .whereType<Map>();
        var okCount = 0;
        var totalCount = 0;
        for (final p in probes) {
          totalCount++;
          final ok = p['ok'] == true;
          if (ok) okCount++;
          final target = p['target']?.toString() ?? 'unknown';
          final tier = p['tier']?.toString() ?? '-';
          final elapsedMs = p['elapsedMs'] ?? p['latencyMs'] ?? 0;
          final status = p['status'];
          final error = p['error']?.toString();
          final detailParts = <String>[
            '${ptiloL10n(context, '档位', 'Tier')}: ${_tierDisplayName(context, tier)}',
            '${elapsedMs}ms',
            if (status != null) 'HTTP $status',
            if (error != null && error.isNotEmpty) error,
          ];
          reports.add(
            _DirectTargetReportView(
              title: _targetDisplayName(context, target),
              statusLabel: ok ? t.ptilo.normal : t.ptilo.failed,
              subtitle: detailParts.join(' · '),
              steps: [
                _DirectStepView(
                  statusLabel: ok ? t.ptilo.pass : t.ptilo.failed,
                  label: _tierDisplayName(context, tier),
                  detail: detailParts.join(' · '),
                  isError: !ok,
                ),
              ],
            ),
          );
        }
        logBuf.writeln(const JsonEncoder.withIndent('  ').convert(report));

        if (illustId != null) {
          await _appendIllustProbe(illustId, reports, logBuf);
        }

        if (!mounted) return;
        final elapsed = report['elapsedMs'] ?? 0;
        final allOk = totalCount > 0 && okCount == totalCount;
        _updateState(() {
          _targets = reports;
          _rawLog = logBuf.toString().trimRight();
          _overallTitle = allOk
              ? ptiloL10n(
                  context,
                  '直连自动调优通过（$okCount/$totalCount）',
                  'Auto-tune passed ($okCount/$totalCount)',
                )
              : ptiloL10n(
                  context,
                  '部分直连目标异常（$okCount/$totalCount）',
                  'Partial direct connectivity ($okCount/$totalCount)',
                );
          _overallSubtitle = ptiloL10n(
            context,
            '总耗时 ${elapsed}ms · ${_bypassProxy ? '已绕过应用和系统代理' : '按当前代理策略执行'}',
            'Total ${elapsed}ms · ${_bypassProxy ? 'Bypassed app & system proxy' : 'Used active proxy policy'}',
          );
        });
      } else {
        await _runFallbackLoopbackProbes(illustId, reports, logBuf);
      }
    } catch (e) {
      if (!mounted) return;
      _updateState(() {
        _overallTitle = t.ptilo.test_failed_e(ph1: e);
        _overallSubtitle = null;
        _rawLog = e.toString();
      });
    } finally {
      if (mounted) _updateState(() => _running = false);
    }
  }

  Future<void> _runLayeredProbe() async {
    if (_running || _invalidIllustId) return;
    final illustId = int.tryParse(_illustCtrl.text.trim());
    _updateState(() {
      _running = true;
      _hasRunOnce = true;
      _logCopied = false;
      _bestImageHostMode = null;
      _overallTitle = t.ptilo.layered_probe_action;
      _overallSubtitle = t.ptilo.layered_probe_running;
      _targets = const [];
      _rawLog = '';
    });

    final reports = <_DirectTargetReportView>[];
    final logBuf = StringBuffer();

    try {
      if (widget.controller.isLiveBackend) {
        final probe = await widget.controller.client
            .runLayeredConnectivityProbeRust(
              includeImageRace: !_skipImage,
              bypassProxy: _bypassProxy,
            );
        final rawLayers = probe['layers'];
        if (rawLayers is List) {
          for (final layer in rawLayers.whereType<Map>()) {
            final ok = layer['ok'] == true;
            final title =
                layer['title']?.toString() ??
                layer['layer']?.toString() ??
                'Layer';
            final ms = layer['latencyMs'];
            final detailParts = <String>[
              if (ms != null) '${ms}ms',
              if (layer['transport'] != null) '${layer['transport']}',
              if (layer['targetIp'] != null) '${layer['targetIp']}',
              if (layer['endpoint'] != null) '${layer['endpoint']}',
              if (layer['detail'] != null) '${layer['detail']}',
              if (layer['ips'] is List && (layer['ips'] as List).isNotEmpty)
                (layer['ips'] as List).join(', '),
            ];
            reports.add(
              _DirectTargetReportView(
                title: title,
                statusLabel: ok ? t.ptilo.normal : t.ptilo.failed,
                subtitle: detailParts.join(' · '),
                steps: [
                  _DirectStepView(
                    statusLabel: ok ? t.ptilo.pass : t.ptilo.failed,
                    label: layer['layer']?.toString() ?? title,
                    detail: detailParts.join(' · '),
                    isError: !ok,
                  ),
                ],
              ),
            );
          }
        }
        String? bestMode;
        final imageRace = probe['imageRace'];
        if (imageRace is Map && imageRace['results'] is List) {
          bestMode = imageRace['bestMode']?.toString();
          final steps = <_DirectStepView>[];
          for (final row in (imageRace['results'] as List).whereType<Map>()) {
            final ok = row['ok'] == true;
            steps.add(
              _DirectStepView(
                statusLabel: ok ? t.ptilo.pass : t.ptilo.failed,
                label: '${row['mode'] ?? ''}',
                detail: ok
                    ? '${row['latencyMs']}ms · ${row['speed'] ?? ''} · ${row['transport'] ?? ''}'
                    : '${row['error'] ?? t.ptilo.failed}',
                isError: !ok,
              ),
            );
          }
          reports.add(
            _DirectTargetReportView(
              title: t.ptilo.image_host_race_action,
              statusLabel: bestMode ?? 'PIXIV',
              subtitle:
                  '${t.ptilo.image_host_apply_auto}: ${bestMode ?? 'PIXIV'}',
              steps: steps,
            ),
          );
        }
        logBuf.writeln(const JsonEncoder.withIndent('  ').convert(probe));
        if (illustId != null) {
          await _appendIllustProbe(illustId, reports, logBuf);
        }
        if (!mounted) return;
        final ok = probe['ok'] == true;
        _updateState(() {
          _targets = reports;
          _bestImageHostMode = bestMode;
          _rawLog = logBuf.toString().trimRight();
          _overallTitle = ok
              ? t.ptilo.network_healthy
              : t.ptilo.some_links_abnormal;
          _overallSubtitle = probe['recommendation']?.toString();
        });
      } else {
        await _runFallbackLoopbackProbes(illustId, reports, logBuf);
      }
    } catch (e) {
      if (!mounted) return;
      _updateState(() {
        _overallTitle = t.ptilo.test_failed_e(ph1: e);
        _overallSubtitle = null;
        _rawLog = e.toString();
      });
    } finally {
      if (mounted) _updateState(() => _running = false);
    }
  }

  Future<void> _runClassicDiagnostics({required bool illustOnly}) async {
    final illustText = _illustCtrl.text.trim();
    final illustId = int.tryParse(illustText);
    if (_running || _invalidIllustId || (illustOnly && illustId == null)) {
      return;
    }

    _updateState(() {
      _running = true;
      _hasRunOnce = true;
      _logCopied = false;
      _bestImageHostMode = null;
      _overallTitle = t.ptilo.testing;
      _overallSubtitle = ptiloL10n(
        context,
        '正在通过 Rust 引擎执行连通性与作品 API 诊断…',
        'Running Rust connectivity & artwork API diagnostics…',
      );
      _targets = const [];
      _rawLog = '';
    });

    final store = widget.settingsStore;
    final effectiveImageHost = _bypassProxy
        ? 'PIXIV'
        : (store.hasKey('network.imageHostMode')
              ? store.stringValue('network.imageHostMode', 'PIXIV')
              : store.stringValue('network.image_host_mode', 'PIXIV'));

    final reports = <_DirectTargetReportView>[];
    final logBuf = StringBuffer();

    try {
      if (!illustOnly) {
        if (widget.controller.isLiveBackend) {
          final diag = await widget.controller.client.diagnoseNetworkRust(
            bypassProxy: _bypassProxy,
            skipImage: _skipImage,
            imageHostMode: effectiveImageHost,
            imageHostDisplayName: _imageHostDisplayName(effectiveImageHost),
          );
          final rawItems = diag['items'];
          if (rawItems is List && rawItems.isNotEmpty) {
            for (final entry in rawItems.whereType<Map>()) {
              final name = entry['name']?.toString() ?? 'Probe';
              final success = entry['success'] == true;
              final message = entry['message']?.toString() ?? '';
              final targetUrl = entry['targetUrl']?.toString() ?? '';
              final transport = entry['transport']?.toString() ?? '';
              final latencyMs = entry['latencyMs'];
              final resolvedIps =
                  (entry['resolvedIps'] as List<Object?>? ?? const [])
                      .whereType<String>()
                      .toList(growable: false);
              final detailParts = <String>[
                if (targetUrl.isNotEmpty) targetUrl,
                if (transport.isNotEmpty) transport,
                if (latencyMs != null) '${latencyMs}ms',
                if (resolvedIps.isNotEmpty) resolvedIps.join(', '),
                if (message.isNotEmpty) message,
              ];
              reports.add(
                _DirectTargetReportView(
                  title: name,
                  statusLabel: success ? t.ptilo.normal : t.ptilo.failed,
                  subtitle: message.isNotEmpty
                      ? message
                      : (success
                            ? t.ptilo.backend_responded_successfully
                            : t.ptilo.call_failed),
                  steps: [
                    _DirectStepView(
                      statusLabel: success ? t.ptilo.pass : t.ptilo.failed,
                      label: transport.isNotEmpty
                          ? transport
                          : t.ptilo.direct_route_solving,
                      detail: detailParts.join(' · '),
                      isError: !success,
                    ),
                  ],
                ),
              );
            }
            logBuf.writeln(const JsonEncoder.withIndent('  ').convert(diag));
          }
        } else {
          await _runFallbackLoopbackProbes(null, reports, logBuf);
        }
      }

      if (illustId != null) {
        await _appendIllustProbe(illustId, reports, logBuf);
      }

      if (!mounted) return;
      final anyFail = reports.any((r) => r.statusLabel == t.ptilo.failed);
      _updateState(() {
        _targets = reports;
        _rawLog = logBuf.toString().trimRight();
        _overallTitle = anyFail
            ? t.ptilo.some_links_abnormal
            : t.ptilo.network_healthy;
        _overallSubtitle = anyFail
            ? t
                  .ptilo
                  .some_probe_items_returned_abnormal_results_expand_the_cards_below_for_details
            : t.ptilo.completed_reports_length_direct_backend_probes(
                ph1: reports.length,
              );
      });
    } catch (e) {
      if (!mounted) return;
      _updateState(() {
        _overallTitle = t.ptilo.test_failed_e(ph1: e);
        _overallSubtitle = null;
        _rawLog = e.toString();
      });
    } finally {
      if (mounted) _updateState(() => _running = false);
    }
  }

  Future<void> _runFallbackLoopbackProbes(
    int? illustId,
    List<_DirectTargetReportView> reports,
    StringBuffer logBuf,
  ) async {
    const resolver = DirectRouteResolver();
    final cfg = _bypassProxy
        ? DirectTransportConfig(
            mode: DirectTransportMode.rhttpSniBypass,
            dohPreset: widget.controller.directNetworkConfig.dohPreset,
          )
        : widget.controller.directNetworkConfig;
    final targets = <({String host, String title})>[
      (host: 'app-api.pixiv.net', title: 'App API (app-api.pixiv.net)'),
      (host: 'oauth.secure.pixiv.net', title: 'OAuth (oauth.secure.pixiv.net)'),
      if (!_skipImage)
        (host: 'i.pximg.net', title: t.ptilo.official_image_host_i_pximg_net),
    ];
    for (final tgt in targets) {
      final plan = resolver.resolve(host: tgt.host, config: cfg);
      reports.add(
        _DirectTargetReportView(
          title: tgt.title,
          statusLabel: t.ptilo.ready,
          subtitle:
              plan.fallbackReason ??
              ptiloL10n(
                context,
                '离线模拟模式：已校验路由规划',
                'Offline loopback mode: route plan verified',
              ),
          steps: [
            _DirectStepView(
              statusLabel: t.ptilo.pass,
              label: t.ptilo.direct_route_solving,
              detail:
                  'Channel: ${plan.effectiveMode.label} · DoH=${plan.dohEndpoint}',
            ),
          ],
        ),
      );
      logBuf.writeln('[${tgt.title}] mode=${plan.effectiveMode.name}');
    }
    final resp = await widget.controller.client.transport.invoke(
      'system.diagnostics',
    );
    if (!mounted) return;
    final diagJson = const JsonEncoder.withIndent(
      '  ',
    ).convert(resp.result ?? {'ok': resp.ok, 'error': resp.error?.message});
    reports.add(
      _DirectTargetReportView(
        title: ptiloL10n(
          context,
          'Rust 引擎连通自检 (system.diagnostics)',
          'Rust Engine Self-Check (system.diagnostics)',
        ),
        statusLabel: resp.ok ? t.ptilo.normal : t.ptilo.failed,
        subtitle: resp.ok
            ? t.ptilo.backend_responded_successfully
            : (resp.error?.message ?? t.ptilo.call_failed),
        steps: [
          _DirectStepView(
            statusLabel: resp.ok ? t.ptilo.pass : t.ptilo.failed,
            label: t.ptilo.bridge_rpc_diagnostic_output,
            detail: diagJson,
            isError: !resp.ok,
          ),
        ],
      ),
    );
    logBuf.writeln('\n[system.diagnostics]\n$diagJson');
    if (illustId != null) {
      await _appendIllustProbe(illustId, reports, logBuf);
    }
    if (!mounted) return;
    final anyFail = reports.any((r) => r.statusLabel == t.ptilo.failed);
    _updateState(() {
      _targets = reports;
      _rawLog = logBuf.toString().trimRight();
      _overallTitle = anyFail
          ? t.ptilo.some_links_abnormal
          : t.ptilo.network_healthy;
      _overallSubtitle = t.ptilo.completed_reports_length_direct_backend_probes(
        ph1: reports.length,
      );
    });
  }

  Future<void> _appendIllustProbe(
    int illustId,
    List<_DirectTargetReportView> reports,
    StringBuffer logBuf,
  ) async {
    final resp = await widget.controller.client.transport.invoke(
      'illustration.detail',
      {'illustId': illustId},
    );
    final detailJson = const JsonEncoder.withIndent(
      '  ',
    ).convert(resp.result ?? {'ok': resp.ok, 'error': resp.error?.message});
    reports.add(
      _DirectTargetReportView(
        title: t.ptilo.artwork_api_probe_illustid(ph1: illustId),
        statusLabel: resp.ok ? t.ptilo.normal : t.ptilo.failed,
        subtitle: resp.ok
            ? t.ptilo.artwork_detail_response_fetched_successfully
            : (resp.error?.message ?? t.ptilo.probe_failed),
        steps: [
          _DirectStepView(
            statusLabel: resp.ok ? t.ptilo.pass : t.ptilo.failed,
            label: 'illustration.detail',
            detail: detailJson,
            isError: !resp.ok,
          ),
        ],
      ),
    );
    logBuf.writeln('\n[illustration.detail #$illustId]\n$detailJson');
  }
}
