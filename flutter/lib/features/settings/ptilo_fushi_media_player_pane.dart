import 'dart:convert';
import 'dart:io';

import 'package:file_selector/file_selector.dart';
import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_media_player/venire_media_player.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_outline_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

typedef PtiloLocalVideoPicker = Future<String?> Function();

typedef PtiloFushiSurfaceBuilder =
    Widget Function(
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
/// - 默认走 `MediaPlayerBackendKind.fushi`（优先 `FushiMediaHostRegistry` 宿主适配器，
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
  static const _kBackendKey = 'media.playerBackend';
  static const _kHwDecKey = 'media.hardwareDecode';
  static const _kDeinterlaceKey = 'media.deinterlace';
  static const _kAutoplayKey = 'media.autoplay';
  static const _kPinnedKey = 'media.controlsPinned';
  static const _kFitKey = 'media.videoFit';
  static const _kHistoryKey = 'media.fushiTestHistory';

  final _sourceCtrl = TextEditingController();
  final _refererCtrl = TextEditingController();
  final _uaCtrl = TextEditingController();
  final _authCtrl = TextEditingController();
  final _jumpKeys = List<GlobalKey>.generate(3, (_) => GlobalKey());

  bool _showHeaders = false;
  int _sessionSerial = 0;
  VideoPageTarget? _activeTarget;
  String? _statusMessage;
  bool _statusIsError = false;

  MediaPlayerBackendKind get _backendKind => MediaPlayerBackendKind.parse(
    widget.settingsStore.stringValue(_kBackendKey, 'fushi'),
  );
  bool get _hwDec => widget.settingsStore.boolValue(_kHwDecKey, true);
  bool get _deinterlace =>
      widget.settingsStore.boolValue(_kDeinterlaceKey, false);
  bool get _autoplay => widget.settingsStore.boolValue(_kAutoplayKey, true);
  bool get _pinned => widget.settingsStore.boolValue(_kPinnedKey, false);
  String get _fitName => widget.settingsStore.stringValue(_kFitKey, 'contain');
  BoxFit get _videoFit => switch (_fitName) {
    'cover' => BoxFit.cover,
    'fill' => BoxFit.fill,
    _ => BoxFit.contain,
  };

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

  String _resolvedBackendId() {
    if (_backendKind == MediaPlayerBackendKind.rossi) return 'rossi.mpv';
    return FushiMediaHostRegistry.instance.hasLiveHostController
        ? 'fushi.host_port'
        : 'fushi.video_player';
  }

  VideoPageSettings _buildSettings(BuildContext context) {
    final reduceMotion =
        widget.settingsStore.boolValue('appearance.reducedMotion', false) ||
        MediaQuery.disableAnimationsOf(context);
    return VideoPageSettings(
      autoplay: _autoplay,
      controlsPinned: _pinned,
      hardwareDecode: _hwDec,
      deinterlace: _deinterlace,
      reduceMotion: reduceMotion,
      playerBackend: _backendKind,
    );
  }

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
    setState(() {
      _activeTarget = target;
      _statusIsError = false;
      _statusMessage = isNetwork
          ? ptiloL10n(
              context,
              '已载入流媒体源（${_resolvedBackendId()}）',
              'Loaded stream source (${_resolvedBackendId()})',
            )
          : ptiloL10n(
              context,
              '已载入本地视频（${_resolvedBackendId()}）',
              'Loaded local video (${_resolvedBackendId()})',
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
    final settings = _buildSettings(context);
    await showDialog<void>(
      context: context,
      barrierColor: Colors.black87,
      builder: (dialogCtx) => Dialog.fullscreen(
        backgroundColor: Colors.black,
        child: Stack(
          children: [
            Positioned.fill(
              child: _buildSurface(
                dialogCtx,
                target: target,
                settings: settings,
                onFullscreen: () => Navigator.of(dialogCtx).pop(),
              ),
            ),
            Positioned(
              top: 16,
              right: 16,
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
  }

  Widget _buildSurface(
    BuildContext context, {
    required VideoPageTarget target,
    required VideoPageSettings settings,
    required VoidCallback onFullscreen,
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
      key: ValueKey('fushi_surface_${target.pageIndex}_${_backendKind.name}'),
      target: target,
      settings: settings,
      fit: _videoFit,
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
              prefixIcon: const Icon(Icons.link_rounded, size: 18),
              border: OutlineInputBorder(
                borderRadius: BorderRadius.circular(999),
                borderSide: BorderSide.none,
              ),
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
                icon: const Icon(Icons.folder_open_rounded, size: 16),
                label: Text(ptiloL10n(context, '选择本地视频', 'Pick Local Video')),
              ),
              OutlinedButton.icon(
                key: const ValueKey('fushi_media_toggle_headers_btn'),
                onPressed: () => setState(() => _showHeaders = !_showHeaders),
                icon: const Icon(Icons.http_rounded, size: 16),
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
                    decoration: const InputDecoration(
                      isDense: true,
                      labelText: 'Referer',
                      border: OutlineInputBorder(),
                    ),
                  ),
                  const SizedBox(height: 8),
                  TextField(
                    key: const ValueKey('fushi_media_header_ua'),
                    controller: _uaCtrl,
                    decoration: const InputDecoration(
                      isDense: true,
                      labelText: 'User-Agent',
                      border: OutlineInputBorder(),
                    ),
                  ),
                  const SizedBox(height: 8),
                  TextField(
                    key: const ValueKey('fushi_media_header_auth'),
                    controller: _authCtrl,
                    decoration: const InputDecoration(
                      isDense: true,
                      labelText: 'Authorization',
                      border: OutlineInputBorder(),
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
                    _resolvedBackendId(),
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
                    icon: const Icon(Icons.fullscreen_rounded, size: 18),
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
            ClipRRect(
              borderRadius: BorderRadius.circular(18),
              child: AspectRatio(
                aspectRatio: 16 / 9,
                child: Container(
                  color: target == null
                      ? scheme.surfaceContainerHighest
                      : Colors.black,
                  child: target == null
                      ? Center(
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
                        )
                      : _buildSurface(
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
              store.setValue(_kBackendKey, kind.name);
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
            ],
          ),
          const SizedBox(height: 12),
          PtiloConnectedPillGroup<String>(
            keyPrefix: 'fushi_media_fit',
            selectedValue: _fitName,
            onSelected: (mode) {
              store.setValue(_kFitKey, mode);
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
              store.setValue(_kHwDecKey, v);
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
              store.setValue(_kDeinterlaceKey, v);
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
              store.setValue(_kAutoplayKey, v);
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
              store.setValue(_kPinnedKey, v);
              setState(() {});
            },
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return VenireExpressiveThemeBridge(
      child: PtiloSettingsDetailScrollScaffold(
        section: PtiloSettingSection.fushiMedia,
        scrollViewKey: const ValueKey('settings_pane_fushiMedia'),
        restorationId: 'section_fushiMedia_scroll',
        backgroundColor: ptiloSettingsPaneBackground(scheme),
        anchorKeys: _jumpKeys,
        declaredSections: ptiloSettingSubsectionsFor(
          context,
          PtiloSettingSection.fushiMedia,
        ),
        header: PtiloSettingsPaneHeader(
          section: PtiloSettingSection.fushiMedia,
          onBack: widget.onBack,
        ),
        children: [
          KeyedSubtree(key: _jumpKeys[0], child: _buildSourceCard(context)),
          VenireSettingsWideSlot(
            key: _jumpKeys[1],
            child: _buildStageCard(context),
          ),
          KeyedSubtree(key: _jumpKeys[2], child: _buildDecoderCard(context)),
        ],
      ),
    );
  }
}
