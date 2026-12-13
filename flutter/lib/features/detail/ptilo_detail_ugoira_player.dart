import 'dart:async';
import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_diagnostics/venire_diagnostics.dart';

import 'package:ptilo_flutter/features/detail/ptilo_context_menu_and_ugoira.dart';
import 'package:ptilo_flutter/features/detail/ptilo_ugoira_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// Called during build so late illustration.detail results can upgrade the cover.
Widget ptiloDetailPreview(
  PtiloArtworkItem art,
  PtiloWorkspaceController controller,
  Widget cover, {
  required PtiloSettingsStore? settingsStore,
  BoxFit fit = BoxFit.contain,
}) {
  final animated =
      art.mediaType == PtiloMediaLens.ugoira ||
      controller.detailCache[art.detailCacheKey]?.summary.isUgoira == true;
  if (!animated ||
      !controller.sourceCapabilities.isPixivBacked(art.sourceId) ||
      art.numericId <= 0) {
    return cover;
  }
  return PtiloDetailUgoiraPlayer(
    key: ValueKey((art.sourceId, art.numericId, controller.client)),
    illustId: art.numericId,
    client: controller.client,
    fallbackChild: cover,
    settingsStore: settingsStore,
    fit: fit,
  );
}

/// Preview only. The reader owns the full frame gallery.
class PtiloDetailUgoiraPlayer extends StatefulWidget {
  const PtiloDetailUgoiraPlayer({
    super.key,
    required this.illustId,
    required this.client,
    required this.fallbackChild,
    this.settingsStore,
    required this.fit,
  });

  final int illustId;
  final PtiloCoreClient client;
  final Widget fallbackChild;
  final PtiloSettingsStore? settingsStore;
  final BoxFit fit;

  @override
  State<PtiloDetailUgoiraPlayer> createState() =>
      _PtiloDetailUgoiraPlayerState();
}

class _PtiloDetailUgoiraPlayerState extends State<PtiloDetailUgoiraPlayer> {
  ui.Codec? _codec;
  ui.FrameInfo? _frame;
  Timer? _timer;
  int _index = -1;
  int? _target;
  bool _decoding = false;
  bool _playing = true;
  bool _visible = false;
  bool _failed = false;
  double _speed = 1;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final visible = TickerMode.of(context);
    if (visible == _visible) return;
    _visible = visible;
    _schedule();
  }

  Future<void> _load() async {
    final coordinator = PtiloUgoiraGifCoordinator.instance;
    try {
      final path = await coordinator.resolveToLocalGifPath(
        widget.client,
        widget.illustId,
      );
      if (!mounted) return;
      if (path == null) {
        setState(() => _failed = true);
        return;
      }
      final bytes = await File(path).readAsBytes();
      if (!mounted) return;
      final codec = await ui.instantiateImageCodec(bytes);
      if (!mounted || codec.frameCount < 2) {
        codec.dispose();
        if (mounted) {
          _fail(StateError('Expected an animated GIF'), StackTrace.current);
        }
        return;
      }
      _codec = codec;
      _target = 0;
      await _advance();
    } catch (error, stack) {
      _fail(error, stack);
    }
  }

  void _fail(Object error, StackTrace stack) {
    if (!mounted) return;
    PtiloUgoiraGifCoordinator.instance.invalidateGifPath(widget.illustId);
    VenireLogHub.instance.recordError(
      error,
      stack,
      message: 'Ugoira preview #${widget.illustId}',
      tag: 'ugoira.preview',
    );
    _codec?.dispose();
    _codec = null;
    _target = null;
    _index = -1;
    _replaceFrame(null);
    setState(() => _failed = true);
  }

  void _replaceFrame(ui.FrameInfo? next) {
    final old = _frame;
    _frame = next;
    if (old != null) {
      WidgetsBinding.instance.addPostFrameCallback((_) => old.image.dispose());
    }
  }

  // A GIF codec is sequential. Keep only the displayed frame and coalesce
  // slider changes while skipping intermediate frames.
  Future<void> _advance() async {
    final codec = _codec;
    if (codec == null || _decoding) return;
    _decoding = true;
    try {
      while (mounted) {
        final next = await codec.getNextFrame();
        if (!mounted) {
          next.image.dispose();
          return;
        }
        _index = (_index + 1) % codec.frameCount;
        if (_target != null && _index != _target) {
          next.image.dispose();
          continue;
        }
        _target = null;
        setState(() => _replaceFrame(next));
        _schedule();
        break;
      }
    } catch (error, stack) {
      _fail(error, stack);
    } finally {
      _decoding = false;
    }
  }

  void _schedule() {
    _timer?.cancel();
    if (!_visible || !_playing || _frame == null) return;
    final ms = _frame!.duration.inMilliseconds;
    _timer = Timer(
      Duration(milliseconds: ((ms > 0 ? ms : 100) / _speed).round()),
      _advance,
    );
  }

  void _seek(int index) {
    _timer?.cancel();
    setState(() => _playing = false);
    if (!_decoding && index == _index) return;
    _target = index;
    _advance();
  }

  @override
  void dispose() {
    _timer?.cancel();
    _codec?.dispose();
    _replaceFrame(null);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final store = widget.settingsStore;
    if (store == null) return _layout(context, false);
    return ListenableBuilder(
      listenable: store,
      builder: (context, _) => _layout(context, ptiloUgoiraOverlay(store)),
    );
  }

  Widget _layout(BuildContext context, bool overlay) {
    final frame = _frame;
    final canvas = frame == null
        ? widget.fallbackChild
        : RepaintBoundary(
            key: const ValueKey('ptilo_detail_ugoira_canvas_boundary'),
            child: RawImage(
              key: const ValueKey('ptilo_detail_ugoira_frame_canvas'),
              image: frame.image,
              fit: widget.fit,
              filterQuality: FilterQuality.medium,
            ),
          );
    final controls = _failed
        ? FilledButton.tonalIcon(
            key: const ValueKey('ptilo_detail_ugoira_retry'),
            onPressed: () {
              setState(() {
                _failed = false;
                _playing = true;
                _speed = 1;
              });
              _load();
            },
            icon: const Icon(Icons.refresh_rounded),
            label: Text(context.t.ptilo.retry),
          )
        : frame == null
        ? const SizedBox.square(
            key: ValueKey('ptilo_detail_ugoira_loading_pill'),
            dimension: 32,
            child: LoadingIndicatorM3E(),
          )
        : PtiloUgoiraControlsOverlay(
            key: const ValueKey('ptilo_detail_ugoira_controls'),
            frameCount: _codec!.frameCount,
            overlay: overlay,
            speed: _speed,
            currentFrame: _target ?? _index,
            playing: _playing,
            onPlayingChanged: (playing) {
              setState(() => _playing = playing);
              _schedule();
            },
            onFrameChanged: _seek,
            onSpeedChanged: (speed) {
              setState(() => _speed = speed);
              _schedule();
            },
          );
    if (!overlay && frame != null) {
      return Column(
        children: [
          Expanded(child: SizedBox.expand(child: canvas)),
          controls,
        ],
      );
    }
    return Stack(
      fit: StackFit.expand,
      children: [
        canvas,
        Positioned(
          left: 8,
          right: 8,
          bottom: 8,
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 560),
              child: controls,
            ),
          ),
        ),
      ],
    );
  }
}
