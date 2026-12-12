import 'dart:convert';
import 'dart:io';

import 'package:file_selector/file_selector.dart';
import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_media_player/venire_media_player.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

import 'package:ptilo_flutter/features/settings/ptilo_media_preferences.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_outline_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

typedef PtiloLocalVideoPicker = Future<String?> Function();

typedef PtiloFushiSurfaceBuilder = Widget Function(
  BuildContext context,
  VideoPageTarget target,
  VideoPageSettings settings,
  BoxFit fit,
  VoidCallback onFullscreen,
);

const List<String> _kFushiVideoExtensions = <String>[
  'mp4',
  'mkv',
  'mov',
  'webm',
  'avi',
  'flv',
  'ts',
  'm4v',
  'wmv',
  'm2ts',
  'm3u8',
];

bool _fushiLooksLikeStream(String raw) {
  final lower = raw.trim().toLowerCase();
  return lower.startsWith('http://') ||
      lower.startsWith('https://') ||
      lower.startsWith('rtsp://') ||
      lower.startsWith('rtmp://') ||
      lower.startsWith('rtmps://') ||
      lower.startsWith('mms://') ||
      lower.startsWith('udp://') ||
      lower.startsWith('rtp://');
}

String _fushiDisplayTitle(String raw) {
  final trimmed = raw.trim();
  if (trimmed.isEmpty) return '';
  final uri = Uri.tryParse(trimmed);
  if (uri != null && uri.pathSegments.isNotEmpty) {
    final last = uri.pathSegments.last.trim();
    if (last.isNotEmpty) return last;
  }
  final normalized = trimmed.replaceAll('\\', '/');
  final slash = normalized.lastIndexOf('/');
  return slash >= 0 && slash + 1 < normalized.length
      ? normalized.substring(slash + 1)
      : trimmed;
}

/// Ptilo 设置「Fushi 播放器」专门测试与配置面板：
/// - 选择 Fushi 后走 `MediaPlayerBackendKind.fushi`（优先 `FushiMediaHostRegistry` 宿主适配器，
///   独立运行时自动落至 `FushiExtractedMediaBackend` / `FushiStandaloneVideoController`）；
/// - 支持流媒体直链（HLS/DASH/MP4/RTSP/RTMP + 自定义 HTTP 头）与本地视频文件选择播放；
/// - 支持最近测试历史回放、全屏测试弹窗以及与 Rossi MPV 后端的实时对照切换。
class PtiloFushiMediaPlayerPane extends StatefulWidget {
  const PtiloFushiMediaPlayerPane({
    super.key,
    required this.settingsStore,
    this.onBack,
    this.filePicker,
    this.surfaceBuilder,
  });

  final PtiloSettingsStore settingsStore;
  final VoidCallback? onBack;
  final PtiloLocalVideoPicker? filePicker;
  final PtiloFushiSurfaceBuilder? surfaceBuilder;

  @override
  State<PtiloFushiMediaPlayerPane> createState() =>
      _PtiloFushiMediaPlayerPaneState();
}

class _PtiloFushiMediaPlayerPaneState extends State<PtiloFushiMediaPlayerPane> {
  static const _kHistoryKey = 'media.fushiTestHistory';

  final _sourceCtrl = TextEditingController();
  final _refererCtrl = TextEditingController();
  final _uaCtrl = TextEditingController();
  final _authCtrl = TextEditingController();
  final _jumpKeys = List<GlobalKey>.generate(3, (_) => GlobalKey());

  bool _showHeaders = false;
  bool _fullscreenOpen = false;
  int _sessionSerial = 0;
  VideoPageTarget? _activeTarget;
  String? _statusMessage;
  bool _statusIsError = false;

  PtiloMediaPreferences get _preferences =>
      PtiloMediaPreferences(widget.settingsStore);
  MediaPlayerBackendKind get _backendKind => _preferences.backend;
  bool get _hwDec => _preferences.hardwareDecode;
  bool get _deinterlace => _preferences.deinterlace;
  bool get _autoplay => _preferences.autoplay;
  bool get _pinned => _preferences.controlsPinned;
  String get _fitName => _preferences.fitName;
  BoxFit get _videoFit => _preferences.fit;

  List<String> get _recentSources {
    final raw = widget.settingsStore.stringValue(_kHistoryKey, '').trim();
    if (raw.isEmpty) return const <String>[];
    try {
      final decoded = jsonDecode(raw);
      if (decoded is List) {
        return decoded
            .whereType<String>()
            .map((e) => e.trim())
            .where((e) => e.isNotEmpty)
            .toList(growable: false);
      }
    } catch (_) {}
    return const <String>[];
  }

  @override
  void dispose() {
    _sourceCtrl.dispose();
    _refererCtrl.dispose();
    _uaCtrl.dispose();
    _authCtrl.dispose();
    super.dispose();
  }

  String _resolvedBackendLabel(BuildContext context) {
    if (_backendKind == MediaPlayerBackendKind.rossi) {
      return ptiloL10n(context, 'Rossi MPV', 'Rossi MPV');
    }
    if (_backendKind == MediaPlayerBackendKind.webview) {
      return context.t.ptilo.video_player_webview;
    }
    return FushiMediaHostRegistry.instance.hasLiveHostController
        ? ptiloL10n(context, 'Fushi 宿主内核', 'Fushi Host')
        : ptiloL10n(context, 'Fushi 独立内核', 'Fushi Engine');
  }

  VideoLabels _buildVideoLabels(BuildContext context) {
    String t(String zh, String en) => ptiloL10n(context, zh, en);
    return VideoLabels(
      play: t('播放', 'Play'),
      pause: t('暂停', 'Pause'),
      backward: t('后退 10 秒', 'Back 10s'),
      forward: t('前进 10 秒', 'Forward 10s'),
      loop: t('切换循环', 'Cycle loop'),
      loopSingle: t('单曲循环', 'Loop single'),
      loopOff: t('关闭循环', 'Loop off'),
      speed: t('倍速', 'Speed'),
      volume: t('音量', 'Volume'),
      subtitles: t('字幕', 'Subtitles'),
      subtitleOff: t('关闭字幕', 'Subtitles off'),
      filters: t('画面滤镜', 'Color filters'),
      resetFilters: t('重置滤镜', 'Reset filters'),
      abLoop: t('A-B 循环', 'A-B loop'),
      abClear: t('清除 A-B', 'Clear A-B'),
      screenshot: t('截图', 'Screenshot'),
      audioOnly: t('仅音频', 'Audio only'),
      seekMode: t('精细定位', 'Seek mode'),
      fullscreen: t('全屏', 'Fullscreen'),
      pin: t('常驻控制栏', 'Pin controls'),
      unpin: t('取消常驻', 'Unpin controls'),
      info: t('媒体信息', 'Media info'),
      frameStepForward: t('下一帧', 'Next frame'),
      frameStepBackward: t('上一帧', 'Previous frame'),
      pip: t('画中画', 'Picture in picture'),
      audio: t('音轨', 'Audio track'),
      audioOff: t('关闭音频', 'Disable audio'),
      more: t('更多', 'More'),
      muted: t('已静音', 'Muted'),
      brightness: t('亮度', 'Brightness'),
      contrast: t('对比度', 'Contrast'),
      saturation: t('饱和度', 'Saturation'),
      reset: t('重置', 'Reset'),
      subSize: t('字号', 'Font size'),
      subBg: t('背景不透明度', 'Background opacity'),
      subBottom: t('底部边距', 'Bottom margin'),
      subLargeYellow: t('大号黄字', 'Large yellow'),
      cannotPlay: t('无法播放该媒体', 'Unable to play media'),
      noBytes: t('缺少可播放路径或数据', 'No playable bytes or path'),
      notAvailable: '—',
      duration: t('总时长', 'Duration'),
      position: t('当前位置', 'Position'),
      size: t('分辨率', 'Dimensions'),
      rotation: t('旋转角度', 'Rotation'),
      dar: t('显示比例', 'Display aspect ratio'),
      fps: t('帧率', 'Frame rate'),
      bitrate: t('码率', 'Bitrate'),
      videoCodec: t('视频编码', 'Video codec'),
      audioCodec: t('音频编码', 'Audio codec'),
      avDrift: t('音画同步偏差', 'A/V drift'),
      loopMode: t('循环模式', 'Loop mode'),
      playbackRate: t('播放倍速', 'Playback rate'),
      abRange: t('A-B 区间', 'A-B range'),
      sidecarSubtitles: t('外挂字幕', 'Sidecar subtitles'),
      playlist: t('文件列表', 'Files'),
      history: t('播放历史', 'History'),
      playerTab: t('播放器', 'Player'),
      previousItem: t('上一个文件', 'Previous file'),
      nextItem: t('下一个文件', 'Next file'),
      clearHistory: t('清空历史', 'Clear history'),
      removeEntry: t('移除记录', 'Remove entry'),
      emptyPlaylist: t('队列中暂无媒体文件', 'No media files in queue'),
      emptyHistory: t('暂无播放历史', 'No playback history yet'),
      completedTag: t('已播完', 'Completed'),
    );
  }

  VideoPageSettings _buildSettings(BuildContext context) =>
      _preferences.settings(context);

  Map<String, String> _collectHeaders() {
    final headers = <String, String>{};
    if (_refererCtrl.text.trim().isNotEmpty) {
      headers['Referer'] = _refererCtrl.text.trim();
    }
    if (_uaCtrl.text.trim().isNotEmpty) {
      headers['User-Agent'] = _uaCtrl.text.trim();
    }
    if (_authCtrl.text.trim().isNotEmpty) {
      headers['Authorization'] = _authCtrl.text.trim();
    }
    return headers;
  }

  Future<void> _recordRecent(String source) async {
    final next = <String>[
      source,
      for (final item in _recentSources)
        if (item != source) item,
    ];
    if (next.length > 6) next.removeRange(6, next.length);
    await widget.settingsStore.setValue(_kHistoryKey, jsonEncode(next));
  }

  Future<void> _loadSource(String rawInput, {String? displayTitle}) async {
    final source = rawInput.trim();
    if (source.isEmpty) {
      setState(() {
        _statusIsError = true;
        _statusMessage = ptiloL10n(
          context,
          '请输入流媒体地址或选择本地视频文件',
          'Enter a stream URL or pick a local video file',
        );
      });
      return;
    }
    final isNetwork = _fushiLooksLikeStream(source);
    if (!isNetwork &&
        widget.surfaceBuilder == null &&
        !File(source).existsSync()) {
      setState(() {
        _statusIsError = true;
        _statusMessage = ptiloL10n(
          context,
          '未找到本地文件：$source',
          'Local file not found: $source',
        );
      });
      return;
    }
    final title = (displayTitle != null && displayTitle.trim().isNotEmpty)
        ? displayTitle.trim()
        : _fushiDisplayTitle(source);
    final target = VideoPageTarget(
      sourcePath: source,
      entryName: title,
      pageIndex: ++_sessionSerial,
      progressKey: 'ptilo_fushi_test::$source',
      resolveDirectPath: () async => source,
      readBytes: () async => null,
      headers: isNetwork ? _collectHeaders() : const <String, String>{},
    );
    _sourceCtrl.text = source;
    final backendLabel = _resolvedBackendLabel(context);
    setState(() {
      _activeTarget = target;
      _statusIsError = false;
      _statusMessage = isNetwork
          ? ptiloL10n(
              context,
              '已载入流媒体源（$backendLabel）',
              'Loaded stream source ($backendLabel)',
            )
          : ptiloL10n(
              context,
              '已载入本地视频（$backendLabel）',
              'Loaded local video ($backendLabel)',
            );
    });
    await _recordRecent(source);
  }

  Future<void> _pickLocalVideo() async {
    final String? path;
    if (widget.filePicker != null) {
      path = await widget.filePicker!();
    } else {
      final file = await openFile(
        acceptedTypeGroups: <XTypeGroup>[
          XTypeGroup(
            label: ptiloL10n(context, '视频文件', 'Video Files'),
            extensions: _kFushiVideoExtensions,
          ),
        ],
      );
      path = file?.path;
    }
    if (!mounted || path == null || path.trim().isEmpty) return;
    await _loadSource(path);
  }

  void _stopAndRelease() {
    setState(() {
      _activeTarget = null;
      _statusIsError = false;
      _statusMessage = ptiloL10n(
        context,
        '播放器会话已停止并释放',
        'Playback session stopped and released',
      );
    });
  }

  Future<void> _openFullscreen(VideoPageTarget target) async {
    setState(() => _fullscreenOpen = true);
    try {
      await showVenireOverlay<void>(
        context: context,
        barrierColor: Colors.black87,
        builder: (dialogCtx) => Dialog.fullscreen(
          backgroundColor: Colors.black,
          child: Stack(
            children: [
              Positioned.fill(
                child: ListenableBuilder(
                  listenable: widget.settingsStore,
                  builder: (context, _) => _buildSurface(
                    context,
                    target: target,
                    settings: _buildSettings(context),
                    onFullscreen: () => Navigator.of(dialogCtx).pop(),
                    isFullscreen: true,
                  ),
                ),
              ),
              PositionedDirectional(
                top: 16,
                start: 16,
                child: FilledButton.tonalIcon(
                  key: const ValueKey('fushi_media_fullscreen_close'),
                  onPressed: () => Navigator.of(dialogCtx).pop(),
                  icon: const GlyphIcon(AppGlyphs.close, size: 16),
                  label: Text(ptiloL10n(dialogCtx, '退出全屏', 'Exit Fullscreen')),
                ),
              ),
            ],
          ),
        ),
      );
    } finally {
      if (mounted) setState(() => _fullscreenOpen = false);
    }
  }

  Widget _buildSurface(
    BuildContext context, {
    required VideoPageTarget target,
    required VideoPageSettings settings,
    required VoidCallback onFullscreen,
    bool isFullscreen = false,
  }) {
    if (widget.surfaceBuilder != null) {
      return widget.surfaceBuilder!(
        context,
        target,
        settings,
        _videoFit,
        onFullscreen,
      );
    }
    return VideoPageSurface(
      key: ValueKey('fushi_surface_${target.pageIndex}'),
      onBackendChanged: (kind) => widget.settingsStore.setValue(
        PtiloMediaPreferences.backendKey,
        kind.name,
      ),
      onControlsPinnedChanged: (pinned) => widget.settingsStore.setValue(
        PtiloMediaPreferences.controlsPinnedKey,
        pinned,
      ),
      participatesInReaderBindings: false,
      active: isFullscreen || !_fullscreenOpen,
      target: target,
      labels: _buildVideoLabels(context),
      settings: settings,
      fit: _videoFit,
      animateWave: false,
      enableZoomPan: isFullscreen,
      enableFramePreview: false,
      enableKeyboardShortcuts: true,
      onFullscreen: onFullscreen,
      onScreenshotTaken: (savedPath) {
        if (!mounted) return;
        VenireToast.show(
          context,
          ptiloL10n(
            context,
            '截图已保存：$savedPath',
            'Screenshot saved: $savedPath',
          ),
          tone: VenireTone.success,
        );
      },
    );
  }

  Widget _buildSourceCard(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final recents = _recentSources;
    return PtiloSettingsGroupCard(
      title: ptiloL10n(context, '播放源与流媒体测试台', 'Media Source & Stream Tester'),
      subtitle: ptiloL10n(
        context,
        '支持 HLS (.m3u8)、DASH (.mpd)、MP4、RTSP/RTMP 网络直链与本机视频文件',
        'Supports HLS (.m3u8), DASH (.mpd), MP4, RTSP/RTMP streams and local videos',
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          TextField(
            key: const ValueKey('fushi_media_source_input'),
            controller: _sourceCtrl,
            decoration: InputDecoration(
              isDense: true,
              filled: true,
              fillColor: scheme.surfaceContainerHigh,
              contentPadding: const EdgeInsets.symmetric(
                horizontal: 16,
                vertical: 12,
              ),
              hintText: ptiloL10n(
                context,
                '输入流媒体 URL（如 .m3u8 / .mp4 / rtsp://）或本地视频路径...',
                'Enter stream URL (.m3u8 / .mp4 / rtsp://) or local file path...',
              ),
              prefixIcon: const GlyphIcon(AppGlyphs.link, size: 18),
            ),
            onSubmitted: _loadSource,
          ),
          const SizedBox(height: 10),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              FilledButton.icon(
                key: const ValueKey('fushi_media_play_btn'),
                onPressed: () => _loadSource(_sourceCtrl.text),
                icon: const GlyphIcon(AppGlyphs.play, size: 16),
                label: Text(ptiloL10n(context, '加载并播放', 'Load & Play')),
              ),
              FilledButton.tonalIcon(
                key: const ValueKey('fushi_media_pick_local_btn'),
                onPressed: _pickLocalVideo,
                icon: const GlyphIcon(AppGlyphs.folder, size: 16),
                label: Text(ptiloL10n(context, '选择本地视频', 'Pick Local Video')),
              ),
              OutlinedButton.icon(
                key: const ValueKey('fushi_media_toggle_headers_btn'),
                onPressed: () => setState(() => _showHeaders = !_showHeaders),
                icon: const VenireAutoGlyphIcon.fromIconData(
                  Icons.http_rounded,
                  size: 16,
                ),
                label: Text(
                  _showHeaders
                      ? ptiloL10n(context, '收起请求头', 'Hide Headers')
                      : ptiloL10n(context, '自定义请求头', 'HTTP Headers'),
                ),
              ),
              if (_activeTarget != null)
                OutlinedButton.icon(
                  key: const ValueKey('fushi_media_stop_btn'),
                  onPressed: _stopAndRelease,
                  icon: const GlyphIcon(AppGlyphs.close, size: 16),
                  label: Text(ptiloL10n(context, '停止并释放', 'Stop & Release')),
                ),
            ],
          ),
          if (_showHeaders) ...[
            const SizedBox(height: 10),
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: scheme.surfaceContainerHighest.withValues(alpha: 0.55),
                borderRadius: BorderRadius.circular(16),
              ),
              child: Column(
                children: [
                  TextField(
                    key: const ValueKey('fushi_media_header_referer'),
                    controller: _refererCtrl,
                    decoration: InputDecoration(
                      isDense: true,
                      labelText: ptiloL10n(context, '来源页（Referer）', 'Referer'),
                    ),
                  ),
                  const SizedBox(height: 8),
                  TextField(
                    key: const ValueKey('fushi_media_header_ua'),
                    controller: _uaCtrl,
                    decoration: InputDecoration(
                      isDense: true,
                      labelText: ptiloL10n(
                        context,
                        '客户端标识（User-Agent）',
                        'User-Agent',
                      ),
                    ),
                  ),
                  const SizedBox(height: 8),
                  TextField(
                    key: const ValueKey('fushi_media_header_auth'),
                    controller: _authCtrl,
                    decoration: InputDecoration(
                      isDense: true,
                      labelText: ptiloL10n(
                        context,
                        '鉴权令牌（Authorization）',
                        'Authorization',
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ],
          if (recents.isNotEmpty) ...[
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: Text(
                    ptiloL10n(context, '最近测试源', 'Recent Test Sources'),
                    style: tt.labelMedium?.copyWith(
                      fontWeight: FontWeight.w700,
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ),
                TextButton(
                  key: const ValueKey('fushi_media_clear_history_btn'),
                  onPressed: () async {
                    await widget.settingsStore.setValue(_kHistoryKey, '[]');
                    if (mounted) setState(() {});
                  },
                  child: Text(ptiloL10n(context, '清空记录', 'Clear')),
                ),
              ],
            ),
            for (var i = 0; i < recents.length; i++)
              PtiloSegmentedTile(
                key: ValueKey('fushi_media_recent_$i'),
                index: i,
                count: recents.length,
                onTap: () => _loadSource(recents[i]),
                child: Row(
                  children: [
                    Icon(
                      _fushiLooksLikeStream(recents[i])
                          ? Icons.wifi_tethering_rounded
                          : Icons.movie_rounded,
                      size: 18,
                      color: scheme.primary,
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            _fushiDisplayTitle(recents[i]),
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: tt.labelLarge?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          Text(
                            recents[i],
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: tt.bodySmall?.copyWith(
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
          if (_statusMessage != null) ...[
            const SizedBox(height: 10),
            Container(
              key: const ValueKey('fushi_media_status_banner'),
              width: double.infinity,
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
              decoration: BoxDecoration(
                color: _statusIsError
                    ? scheme.errorContainer
                    : scheme.primaryContainer.withValues(alpha: 0.7),
                borderRadius: BorderRadius.circular(14),
              ),
              child: Text(
                _statusMessage!,
                style: tt.bodySmall?.copyWith(
                  color: _statusIsError
                      ? scheme.onErrorContainer
                      : scheme.onPrimaryContainer,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }

  Widget _buildStageCard(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final target = _activeTarget;
    final isNetwork =
        target != null && _fushiLooksLikeStream(target.sourcePath);
    return M3ECard(
      key: const ValueKey('fushi_media_stage_card'),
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
                Icon(
                  Icons.smart_display_rounded,
                  size: 20,
                  color: scheme.primary,
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    target?.entryName ??
                        ptiloL10n(context, 'Fushi 实时播放画布', 'Fushi Live Stage'),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: tt.titleSmall?.copyWith(
                      fontWeight: FontWeight.w800,
                      color: scheme.primary,
                    ),
                  ),
                ),
                Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 3,
                  ),
                  decoration: BoxDecoration(
                    color: scheme.secondaryContainer,
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Text(
                    _resolvedBackendLabel(context),
                    style: tt.labelSmall?.copyWith(
                      color: scheme.onSecondaryContainer,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ),
                if (target != null) ...[
                  const SizedBox(width: 8),
                  IconButton.filledTonal(
                    key: const ValueKey('fushi_media_fullscreen_btn'),
                    tooltip: ptiloL10n(context, '全屏测试', 'Fullscreen'),
                    onPressed: () => _openFullscreen(target),
                    icon: const GlyphIcon(AppGlyphs.fullscreen, size: 18),
                  ),
                ],
              ],
            ),
            if (target != null) ...[
              const SizedBox(height: 4),
              Text(
                '${isNetwork ? ptiloL10n(context, '流媒体', 'Stream') : ptiloL10n(context, '本地文件', 'Local')} · ${target.sourcePath}',
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
            ],
            const SizedBox(height: 12),
            AspectRatio(
              aspectRatio: 16 / 9,
              child: target == null
                  ? ClipRRect(
                      borderRadius: BorderRadius.circular(18),
                      child: ColoredBox(
                        color: scheme.surfaceContainerHighest,
                        child: Center(
                          child: Padding(
                            padding: const EdgeInsets.all(24),
                            child: Column(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                Icon(
                                  Icons.play_circle_outline_rounded,
                                  size: 44,
                                  color: scheme.onSurfaceVariant,
                                ),
                                const SizedBox(height: 10),
                                Text(
                                  ptiloL10n(
                                    context,
                                    '尚未加载测试视频',
                                    'No test video loaded yet',
                                  ),
                                  style: tt.titleSmall?.copyWith(
                                    fontWeight: FontWeight.w700,
                                  ),
                                ),
                                const SizedBox(height: 4),
                                Text(
                                  ptiloL10n(
                                    context,
                                    '输入流媒体地址或选择本地视频文件即可启动 Fushi 播放器',
                                    'Enter a stream URL or pick a local video above to launch Fushi player',
                                  ),
                                  textAlign: TextAlign.center,
                                  style: tt.bodySmall?.copyWith(
                                    color: scheme.onSurfaceVariant,
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ),
                      ),
                    )
                  : ClipRect(
                      child: ColoredBox(
                        color: Colors.black,
                        child: _buildSurface(
                          context,
                          target: target,
                          settings: _buildSettings(context),
                          onFullscreen: () => _openFullscreen(target),
                        ),
                      ),
                    ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildDecoderCard(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final store = widget.settingsStore;
    return PtiloSettingsGroupCard(
      title: ptiloL10n(context, '内核与解码参数', 'Engine & Decoder Parameters'),
      subtitle: ptiloL10n(
        context,
        '切换后端或调整硬解/去隔行后会立即应用于当前测试会话并持久保存',
        'Backend and decoder switches persist immediately and apply to the active session',
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            ptiloL10n(context, '播放器内核后端', 'Player Backend'),
            style: tt.labelMedium?.copyWith(
              fontWeight: FontWeight.w700,
              color: scheme.onSurfaceVariant,
            ),
          ),
          const SizedBox(height: 6),
          PtiloConnectedPillGroup<MediaPlayerBackendKind>(
            keyPrefix: 'fushi_media_backend',
            selectedValue: _backendKind,
            onSelected: (kind) {
              store.setValue(PtiloMediaPreferences.backendKey, kind.name);
              setState(() {});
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
          const SizedBox(height: 12),
          PtiloConnectedPillGroup<String>(
            keyPrefix: 'fushi_media_fit',
            selectedValue: _fitName,
            onSelected: (mode) {
              store.setValue(PtiloMediaPreferences.fitKey, mode);
              setState(() {});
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
          const SizedBox(height: 12),
          PtiloSegmentedSwitchTile(
            tileKey: const ValueKey('fushi_media_switch_hwdec'),
            index: 0,
            count: 4,
            icon: Icons.memory_rounded,
            title: ptiloL10n(context, '启用硬件解码 (hwdec)', 'Hardware Decode'),
            value: _hwDec,
            onChanged: (v) {
              store.setValue(PtiloMediaPreferences.hardwareDecodeKey, v);
              setState(() {});
            },
          ),
          PtiloSegmentedSwitchTile(
            tileKey: const ValueKey('fushi_media_switch_deinterlace'),
            index: 1,
            count: 4,
            icon: Icons.deblur_rounded,
            title: ptiloL10n(context, '去隔行扫描 (Deinterlace)', 'Deinterlace'),
            value: _deinterlace,
            onChanged: (v) {
              store.setValue(PtiloMediaPreferences.deinterlaceKey, v);
              setState(() {});
            },
          ),
          PtiloSegmentedSwitchTile(
            tileKey: const ValueKey('fushi_media_switch_autoplay'),
            index: 2,
            count: 4,
            icon: Icons.play_arrow_rounded,
            title: ptiloL10n(context, '加载后自动播放', 'Autoplay on Load'),
            value: _autoplay,
            onChanged: (v) {
              store.setValue(PtiloMediaPreferences.autoplayKey, v);
              setState(() {});
            },
          ),
          PtiloSegmentedSwitchTile(
            tileKey: const ValueKey('fushi_media_switch_pinned'),
            index: 3,
            count: 4,
            icon: Icons.push_pin_rounded,
            title: ptiloL10n(context, '常驻控制栏', 'Pin Control Overlay'),
            value: _pinned,
            onChanged: (v) {
              store.setValue(PtiloMediaPreferences.controlsPinnedKey, v);
              setState(() {});
            },
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) => ListenableBuilder(
    listenable: widget.settingsStore,
    builder: (context, _) => _buildPane(context),
  );

  Widget _buildPane(BuildContext context) {
    final sections = ptiloSettingSubsectionsFor(
      context,
      PtiloSettingSection.fushiMedia,
    );
    Widget anchor(int index, Widget child) => VenireSettingSectionAnchor(
      sectionId: sections[index].id,
      title: sections[index].title,
      icon: sections[index].icon,
      child: child,
    );
    final scheme = Theme.of(context).colorScheme;
    return VenireExpressiveThemeBridge(
      child: PtiloSettingsDetailScrollScaffold(
        section: PtiloSettingSection.fushiMedia,
        scrollViewKey: const ValueKey('settings_pane_fushiMedia'),
        restorationId: 'section_fushiMedia_scroll',
        backgroundColor: ptiloSettingsPaneBackground(scheme),
        anchorKeys: _jumpKeys,
        declaredSections: sections,
        header: PtiloSettingsPaneHeader(
          section: PtiloSettingSection.fushiMedia,
          onBack: widget.onBack,
        ),
        children: [
          anchor(0, _buildSourceCard(context)),
          VenireSettingsWideSlot(child: anchor(1, _buildStageCard(context))),
          KeyedSubtree(key: _jumpKeys[2], child: _buildDecoderCard(context)),
        ],
      ),
    );
  }
}
