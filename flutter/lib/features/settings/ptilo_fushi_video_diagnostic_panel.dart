import 'dart:async';

import 'package:file_selector/file_selector.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_media_player/venire_media_player.dart';

import 'package:ptilo_flutter/features/settings/ptilo_media_preferences.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

part 'ptilo_fushi_video_diagnostic_probes_part.dart';

typedef PtiloSubtitleFilePicker = Future<String?> Function();

const List<String> _kSubtitleExtensions = <String>[
  'srt',
  'ass',
  'ssa',
  'vtt',
  'sub',
];

/// Fushi 视频专项测试台：替代传统设置项列表，提供实时遥测仪表盘、
/// 引擎 A/B 切换、帧步进/A-B/跳转历史/长按倍速/字幕同步/滤镜探针、
/// Fushi MPV 内核开关矩阵与实时诊断事件日志。
class PtiloFushiVideoDiagnosticPanel extends StatefulWidget {
  const PtiloFushiVideoDiagnosticPanel({
    super.key,
    required this.settingsStore,
    required this.controller,
    required this.logs,
    required this.onLog,
    required this.onClearLogs,
    this.subtitleFilePicker,
  });

  final PtiloSettingsStore settingsStore;
  final ReaderVideoController? controller;
  final List<String> logs;
  final ValueChanged<String> onLog;
  final VoidCallback onClearLogs;
  final PtiloSubtitleFilePicker? subtitleFilePicker;

  @override
  State<PtiloFushiVideoDiagnosticPanel> createState() =>
      _PtiloFushiVideoDiagnosticPanelState();
}

class _PtiloFushiVideoDiagnosticPanelState
    extends State<PtiloFushiVideoDiagnosticPanel> {
  double? _lastAvDriftMs;
  bool _probingDrift = false;
  String _activeFilterPreset = 'neutral';

  PtiloMediaPreferences get _prefs =>
      PtiloMediaPreferences(widget.settingsStore);

  Future<void> _probeAvDrift(ReaderVideoController controller) async {
    if (_probingDrift) return;
    setState(() => _probingDrift = true);
    try {
      final drift = await controller.readAvDriftMs();
      if (!mounted) return;
      setState(() => _lastAvDriftMs = drift);
      widget.onLog('A/V drift sampled: ${drift.toStringAsFixed(2)} ms');
    } finally {
      if (mounted) setState(() => _probingDrift = false);
    }
  }

  Future<void> _pickAndLoadSubtitle(ReaderVideoController controller) async {
    final String? path;
    if (widget.subtitleFilePicker != null) {
      path = await widget.subtitleFilePicker!();
    } else {
      final file = await openFile(
        acceptedTypeGroups: <XTypeGroup>[
          XTypeGroup(
            label: ptiloL10n(context, '字幕文件', 'Subtitle Files'),
            extensions: _kSubtitleExtensions,
          ),
        ],
      );
      path = file?.path;
    }
    if (!mounted || path == null || path.trim().isEmpty) return;
    await controller.addSubtitleFile(path.trim());
    widget.onLog('Loaded external subtitle: ${path.trim()}');
  }

  Future<void> _applyFilterPreset(
    ReaderVideoController controller,
    String id,
    VideoFilterState state,
  ) async {
    setState(() => _activeFilterPreset = id);
    await controller.setFilter(state);
    widget.onLog(
      'Filter preset "$id" (B:${state.brightness} C:${state.contrast} S:${state.saturation})',
    );
  }

  Future<void> _toggleHoldSpeedProbe(ReaderVideoController controller) async {
    if (controller.isFushiHoldSpeedActive) {
      await controller.endFushiSpeedHold();
      widget.onLog(
        'Hold-speed released → ${controller.snapshot.playbackRate.toStringAsFixed(2)}×',
      );
      return;
    }
    if (controller.beginFushiSpeedHold()) {
      await controller.setTemporaryFushiRate(2.0);
      widget.onLog('Hold-speed active → 2.00×');
    }
  }

  @override
  Widget build(BuildContext context) {
    final controller = widget.controller;
    if (controller == null) {
      return _buildPanel(context, null);
    }
    return ListenableBuilder(
      listenable: controller,
      builder: (context, _) => _buildPanel(context, controller),
    );
  }

  Widget _buildPanel(BuildContext context, ReaderVideoController? controller) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return M3ECard(
      key: const ValueKey('fushi_video_diagnostic_panel'),
      variant: M3ECardVariant.filled,
      color: ptiloSettingsCardBackground(scheme),
      borderRadius: BorderRadius.circular(24),
      elevation: 0,
      padding: const EdgeInsets.all(16),
      child: Material(
        type: MaterialType.transparency,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(Icons.biotech_rounded, size: 20, color: scheme.primary),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    ptiloL10n(
                      context,
                      '视频专项测试台',
                      'Video Diagnostic Workbench',
                    ),
                    style: tt.titleSmall?.copyWith(
                      fontWeight: FontWeight.w800,
                      color: scheme.primary,
                    ),
                  ),
                ),
                _buildSessionBadge(context, controller),
              ],
            ),
            const SizedBox(height: 4),
            Text(
              ptiloL10n(
                context,
                '实时观测解码遥测、A/B 切换内核并逐项验证帧步进、跳转历史、倍速与字幕同步',
                'Inspect live telemetry, A/B test engines, and probe frame step, jump history, speed hold & subtitle sync',
              ),
              style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 14),
            _buildEngineAndFitSection(context),
            const VenireDivider(height: 24),
            _buildTelemetrySection(context, controller),
            const VenireDivider(height: 24),
            _buildProbesSection(context, controller),
            const VenireDivider(height: 24),
            _buildMpvMatrixSection(context),
            const VenireDivider(height: 24),
            _buildLogSection(context),
          ],
        ),
      ),
    );
  }

  Widget _buildSessionBadge(
    BuildContext context,
    ReaderVideoController? controller,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final phase = controller?.snapshot.phase;
    final label = controller == null
        ? ptiloL10n(context, '未挂载会话', 'Idle')
        : '${controller.snapshot.backendId ?? _prefs.backend.name} · ${phase!.name}';
    final isFailed = phase == VideoEnginePhase.failed;
    return Container(
      key: const ValueKey('fushi_diag_session_badge'),
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: isFailed ? scheme.errorContainer : scheme.secondaryContainer,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        label,
        style: tt.labelSmall?.copyWith(
          color: isFailed
              ? scheme.onErrorContainer
              : scheme.onSecondaryContainer,
          fontWeight: FontWeight.w800,
        ),
      ),
    );
  }

  Widget _buildEngineAndFitSection(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final store = widget.settingsStore;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          ptiloL10n(context, '引擎 A/B 对照与画面适配', 'Engine A/B & Viewport Fit'),
          style: tt.labelMedium?.copyWith(
            fontWeight: FontWeight.w700,
            color: scheme.onSurfaceVariant,
          ),
        ),
        const SizedBox(height: 8),
        PtiloConnectedPillGroup<MediaPlayerBackendKind>(
          keyPrefix: 'fushi_media_backend',
          selectedValue: _prefs.backend,
          onSelected: (kind) {
            store.setValue(PtiloMediaPreferences.backendKey, kind.name);
            widget.onLog('Switched backend → ${kind.name}');
          },
          options: [
            (
              value: MediaPlayerBackendKind.fushi,
              label: ptiloL10n(context, 'Fushi 独立内核', 'Fushi Engine'),
              icon: Icons.smart_display_rounded,
            ),
            (
              value: MediaPlayerBackendKind.rossi,
              label: ptiloL10n(context, 'Rossi MPV 对照', 'Rossi MPV'),
              icon: Icons.movie_filter_rounded,
            ),
            (
              value: MediaPlayerBackendKind.webview,
              label: context.t.ptilo.video_player_webview,
              icon: Icons.public_rounded,
            ),
          ],
        ),
        const SizedBox(height: 8),
        PtiloConnectedPillGroup<String>(
          keyPrefix: 'fushi_media_fit',
          selectedValue: _prefs.fitName,
          onSelected: (mode) {
            store.setValue(PtiloMediaPreferences.fitKey, mode);
            widget.onLog('Viewport fit → $mode');
          },
          options: [
            (
              value: 'contain',
              label: ptiloL10n(context, '完整适应', 'Contain'),
              icon: null,
            ),
            (
              value: 'cover',
              label: ptiloL10n(context, '裁切铺满', 'Cover'),
              icon: null,
            ),
            (
              value: 'fill',
              label: ptiloL10n(context, '拉伸填充', 'Fill'),
              icon: null,
            ),
          ],
        ),
      ],
    );
  }

  Widget _buildTelemetrySection(
    BuildContext context,
    ReaderVideoController? controller,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final snap = controller?.snapshot;
    final meta = controller?.transport?.metadata;
    final resolution = (meta != null && meta.width > 0 && meta.height > 0)
        ? '${meta.width}×${meta.height}'
        : '—';
    final fpsText = (meta?.frameRate != null && meta!.frameRate! > 0)
        ? '${meta.frameRate!.toStringAsFixed(2)} fps'
        : '—';
    final codecText = [
      if (meta?.videoCodec case final vc? when vc.isNotEmpty) vc,
      if (meta?.audioCodec case final ac? when ac.isNotEmpty) ac,
    ].join(' / ');
    final bitrateText = (meta?.bitrateKbps != null && meta!.bitrateKbps! > 0)
        ? '${meta.bitrateKbps} kbps'
        : '—';
    final subCount = controller?.transport?.subtitleTracks.length ?? 0;
    final audioCount = controller?.transport?.audioTracks.length ?? 0;
    final chapterCount = snap?.chapters.length ?? 0;
    final subDelayMs = controller?.subtitleDelay.inMilliseconds ?? 0;
    final subDelayText = '${subDelayMs >= 0 ? '+' : ''}${subDelayMs}ms';
    final timelineText = snap == null
        ? '00:00 / 00:00'
        : '${formatVideoTime(snap.currentTime)} / ${formatVideoTime(snap.duration)}';
    final driftText = _lastAvDriftMs == null
        ? '—'
        : '${_lastAvDriftMs!.toStringAsFixed(1)} ms';
    final liveSubtitle = controller?.fushiPrimarySubtitleText;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Expanded(
              child: Text(
                ptiloL10n(context, '实时播放与解码遥测', 'Live Playback Telemetry'),
                style: tt.labelMedium?.copyWith(
                  fontWeight: FontWeight.w700,
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ),
            TextButton.icon(
              key: const ValueKey('fushi_diag_probe_av_drift'),
              onPressed: controller == null || _probingDrift
                  ? null
                  : () => _probeAvDrift(controller),
              icon: const Icon(Icons.av_timer_rounded, size: 16),
              label: Text(
                ptiloL10n(context, '采样音画漂移', 'Sample A/V Drift'),
              ),
            ),
          ],
        ),
        const SizedBox(height: 8),
        Wrap(
          key: const ValueKey('fushi_diag_telemetry_grid'),
          spacing: 8,
          runSpacing: 8,
          children: [
            _TelemetryTile(
              label: ptiloL10n(context, '状态', 'State'),
              value: snap == null
                  ? 'Idle'
                  : [
                      snap.playing ? 'Playing' : 'Paused',
                      if (snap.buffering) 'Buffering',
                      if (controller!.seekInFlight) 'Seeking',
                    ].join(' · '),
            ),
            _TelemetryTile(
              label: ptiloL10n(context, '时间轴', 'Timeline'),
              value: timelineText,
            ),
            _TelemetryTile(
              label: ptiloL10n(context, '分辨率 / 帧率', 'Resolution / FPS'),
              value: '$resolution · $fpsText',
            ),
            _TelemetryTile(
              label: ptiloL10n(context, '编解码 / 码率', 'Codecs / Bitrate'),
              value:
                  '${codecText.isEmpty ? '—' : codecText} · $bitrateText',
            ),
            _TelemetryTile(
              label: ptiloL10n(context, '倍速 / 字幕延迟', 'Rate / Sub Delay'),
              value: snap == null
                  ? '1.00× · 0ms'
                  : '${snap.playbackRate.toStringAsFixed(2)}×${controller!.isFushiHoldSpeedActive ? ' (Hold)' : ''} · $subDelayText',
            ),
            _TelemetryTile(
              label: ptiloL10n(context, '音画漂移', 'A/V Drift'),
              value: driftText,
            ),
            _TelemetryTile(
              label: ptiloL10n(context, '轨道 / 章节', 'Tracks / Chapters'),
              value: 'Sub $subCount · Audio $audioCount · Ch $chapterCount',
            ),
            _TelemetryTile(
              label: ptiloL10n(context, '跳转历史栈', 'Jump Stack'),
              value: controller == null
                  ? '0 ↶ / 0 ↷'
                  : '${controller.fushiJumpBackCount} ↶ / ${controller.fushiJumpForwardCount} ↷',
            ),
          ],
        ),
        if (snap?.failureReason case final err? when err.isNotEmpty) ...[
          const SizedBox(height: 8),
          Container(
            width: double.infinity,
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
            decoration: BoxDecoration(
              color: scheme.errorContainer,
              borderRadius: BorderRadius.circular(12),
            ),
            child: Text(
              err,
              style: tt.bodySmall?.copyWith(color: scheme.onErrorContainer),
            ),
          ),
        ],
        if (liveSubtitle != null) ...[
          const SizedBox(height: 10),
          Container(
            key: const ValueKey('fushi_diag_live_subtitle'),
            width: double.infinity,
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
            decoration: BoxDecoration(
              color: scheme.surfaceContainerHighest.withValues(alpha: 0.7),
              borderRadius: BorderRadius.circular(14),
            ),
            child: Row(
              children: [
                Expanded(
                  child: SelectableText(
                    liveSubtitle,
                    style: tt.bodySmall?.copyWith(fontWeight: FontWeight.w600),
                  ),
                ),
                const SizedBox(width: 8),
                IconButton.filledTonal(
                  key: const ValueKey('fushi_diag_copy_subtitle'),
                  tooltip: ptiloL10n(context, '复制当前字幕', 'Copy subtitle'),
                  onPressed: () async {
                    await Clipboard.setData(ClipboardData(text: liveSubtitle));
                    widget.onLog('Copied live subtitle to clipboard');
                  },
                  icon: const Icon(Icons.content_copy_rounded, size: 16),
                ),
              ],
            ),
          ),
        ],
      ],
    );
  }

}

class _TelemetryTile extends StatelessWidget {
  const _TelemetryTile({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Container(
      constraints: const BoxConstraints(minWidth: 144),
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerHigh,
        borderRadius: BorderRadius.circular(14),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(
            label,
            style: tt.labelSmall?.copyWith(
              color: scheme.onSurfaceVariant,
              fontWeight: FontWeight.w600,
            ),
          ),
          const SizedBox(height: 2),
          Text(
            value,
            style: tt.labelMedium?.copyWith(
              fontWeight: FontWeight.w700,
              fontFeatures: const <FontFeature>[FontFeature.tabularFigures()],
            ),
          ),
        ],
      ),
    );
  }
}
