import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_diagnostics/venire_diagnostics.dart';

import 'package:ptilo_flutter/features/settings/ptilo_direct_test_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_performance_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 注册 Ptilo 的 Rust 日志同步器、RPC 遥测钩子与全局未捕获异常捕获（Release 构建开箱即用）。
void installPtiloDiagnosticsHooks({
  required PtiloCoreClient client,
  String appName = 'Ptilo',
}) {
  VenireLogHub.instance.installGlobalErrorHooks(appName: appName);
  VenirePerformanceMonitor.instance.attachFrameObserver();

  PtiloRustFrbTransport.onRpcTelemetry = ({
    required String method,
    required int durationMs,
    required bool ok,
    String? errorCode,
    String? errorMessage,
  }) {
    if (method == 'system.logs' || method == 'system.logs_clear') return;
    final isHotMedia =
        method == 'media.fetch_image' || method == 'media.prefetch_images';
    // 高频发现页缩略图直连通道仅在失败或慢请求时写日志，避免 120Hz 滑动期刷屏与额外分配。
    if (!isHotMedia || !ok || durationMs >= 1500) {
      VenireLogHub.instance.recordRpc(
        method: method,
        durationMs: durationMs,
        ok: ok,
        errorCode: errorCode,
        errorMessage: errorMessage,
      );
    }
    VenirePerformanceMonitor.instance.recordNetworkRequest(
      target: method,
      method: isHotMedia ? 'DIRECT' : 'RPC',
      durationMs: durationMs,
      isError: !ok,
      statusLabel: ok ? null : (errorCode ?? 'ERR'),
    );
  };

  VenireLogHub.instance.registerRustLogProvider(
    fetcher: () async {
      final resp = await client.transport.invoke('system.logs', const {
        'limit': 200,
      });
      final root = resp.result;
      if (!resp.ok || root is! Map) return const <VenireLogEntry>[];
      final data = root['data'];
      if (data is! Map) return const <VenireLogEntry>[];
      final rawEntries = data['entries'];
      if (rawEntries is! List) return const <VenireLogEntry>[];
      return rawEntries.whereType<Map>().map((item) {
        final tsMs = (item['timestampMs'] as num?)?.toInt() ?? 0;
        final levelStr = (item['level']?.toString() ?? 'INFO').toUpperCase();
        final level = switch (levelStr) {
          'ERROR' => VenireLogLevel.error,
          'WARN' => VenireLogLevel.warn,
          'DEBUG' => VenireLogLevel.debug,
          _ => VenireLogLevel.info,
        };
        return VenireLogEntry(
          id: 'rs_${item['seq'] ?? tsMs}',
          timestamp: tsMs > 0
              ? DateTime.fromMillisecondsSinceEpoch(tsMs)
              : DateTime.now(),
          level: level,
          source: VenireLogSource.rust,
          tag: item['target']?.toString() ?? 'rust',
          message: item['message']?.toString() ?? '',
          durationMs: (item['durationMs'] as num?)?.toInt(),
        );
      }).toList(growable: false);
    },
    clearer: () async {
      await client.transport.invoke('system.logs_clear', const {});
    },
  );

  VenirePerformanceMonitor.instance.registerRustMetricsProvider(() async {
    final resp = await client.transport.invoke('system.logs', const {
      'limit': 1,
    });
    final root = resp.result;
    if (!resp.ok || root is! Map) return VenireRustEngineMetrics.unavailable;
    final data = root['data'];
    if (data is! Map) return VenireRustEngineMetrics.unavailable;
    final stats = data['stats'];
    if (stats is! Map) return VenireRustEngineMetrics.unavailable;
    return VenireRustEngineMetrics(
      available: true,
      extraStats: <String, String>{
        'Rust RPC 总数': '${stats['totalRpc'] ?? 0}',
        '直连图片数': '${stats['totalDirectImages'] ?? 0}',
        'Rust 错误': '${stats['totalErrors'] ?? 0}',
        '平均耗时': '${stats['avgDurationMs'] ?? 0} ms',
        '日志缓冲': '${stats['bufferedCount'] ?? 0}/${stats['capacity'] ?? 400}',
      },
    );
  });
}

/// Ptilo 调试与性能监控中心设置面板（复用共享 `VenireDiagnosticsCenterView` + 联动直连网络诊断与刷新率档位）。
class PtiloDiagnosticsCenterPane extends StatefulWidget {
  const PtiloDiagnosticsCenterPane({
    super.key,
    required this.controller,
    required this.settingsStore,
    this.onBack,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final VoidCallback? onBack;

  @override
  State<PtiloDiagnosticsCenterPane> createState() =>
      _PtiloDiagnosticsCenterPaneState();
}

class _PtiloDiagnosticsCenterPaneState
    extends State<PtiloDiagnosticsCenterPane> {
  bool _showDirectTest = false;

  @override
  void initState() {
    super.initState();
    installPtiloDiagnosticsHooks(client: widget.controller.client);
  }

  @override
  Widget build(BuildContext context) {
    if (_showDirectTest) {
      return PtiloDirectTestPane(
        controller: widget.controller,
        settingsStore: widget.settingsStore,
        onBack: () => setState(() => _showDirectTest = false),
      );
    }
    final scheme = Theme.of(context).colorScheme;
    return VenireExpressiveThemeBridge(
      child: Material(
        color: ptiloSettingsPaneBackground(scheme),
        child: VenireDiagnosticsCenterView(
          appName: 'Ptilo',
          onBack: widget.onBack,
          headerExtra: Align(
            alignment: Alignment.centerLeft,
            child: OutlinedButton.icon(
              key: const ValueKey('ptilo_diag_open_direct_test_btn'),
              onPressed: () => setState(() => _showDirectTest = true),
              icon: const GlyphIcon(AppGlyphs.networkCheck, size: 17),
              label: const Text('打开 Rust 直连与分层网络探测'),
            ),
          ),
          performanceExtra: PtiloPerformanceSettings(
            store: widget.settingsStore,
          ),
        ),
      ),
    );
  }
}
