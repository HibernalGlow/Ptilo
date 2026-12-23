import 'dart:async';
import 'dart:collection';
import 'dart:convert';
import 'dart:io';
import 'dart:math' as math;

import 'package:crypto/crypto.dart';
import 'package:flutter/foundation.dart' show ValueListenable, mapEquals;
import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_request_scheduler/venire_request_scheduler.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import '../workspace/ptilo_breeze_site_adapter.dart';
import 'ptilo_lru_cache.dart';
import 'ptilo_performance.dart';

part 'ptilo_image_cache_coordinator.dart';

typedef PtiloImageLoadPriority = VenireRequestPriority;

/// 1:1 对齐原版 `PtiloAsyncImage`：
/// 支持纯血 Kotlin ECH 磁盘缓存代理、Pixiv Referer 直连回退、淡入动画与失败重试。
class PtiloAsyncImage extends StatefulWidget {
  const PtiloAsyncImage({
    super.key,
    required this.url,
    required this.client,
    this.thumbnailUrl,
    this.fit = BoxFit.cover,
    this.fallbackTopColor,
    this.fallbackBottomColor,
    this.fallbackIcon,
    this.allowRetry = false,
    this.headers,
    this.isThumbnail = false,
    this.decodeLogicalWidth,
    this.priority,
    this.onImageSize,
  });

  final String url;
  final PtiloCoreClient? client;

  /// 可选缩略图 URL：原图尚未下载或首帧未解码前先显示已缓存缩略图，
  /// 原图就绪后在其上方平滑交叉淡入，消除黑屏与闪屏。
  final String? thumbnailUrl;
  final BoxFit fit;
  final Color? fallbackTopColor;
  final Color? fallbackBottomColor;
  final IconData? fallbackIcon;
  final bool allowRetry;
  final Map<String, String>? headers;

  /// Feed previews and avatars may trade decode resolution for memory.
  /// Detail and reading surfaces retain their existing decode policy.
  final bool isThumbnail;

  /// Stable decode size for a canvas that changes its paint bounds mid-gesture.
  /// Other images continue to use their layout width.
  final double? decodeLogicalWidth;

  /// 显式指定图片下载调度优先级；未指定时详情原图默认 [PtiloImageLoadPriority.high]，缩略图默认 [PtiloImageLoadPriority.normal]。
  final PtiloImageLoadPriority? priority;

  /// 首帧解码后回报图片像素尺寸；仅用于未知画幅卡片的瀑布流重排。
  final ValueChanged<Size>? onImageSize;

  static const String defaultExternalUserAgent =
      'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';

  static const Map<String, String> pixivHeaders = {
    'Referer': 'https://app-api.pixiv.net/',
    'User-Agent': 'PixivAndroidApp/5.0.234 (Android 11; Pixel 5)',
  };

  static const Map<String, String> pawchiveHeaders = {
    'Referer': 'https://pawchive.pw/',
    'User-Agent': 'Prisma/4.2.4-beta.2 Flutter local booru browser',
  };

  static const Map<String, String> aibooruHeaders = {
    'Referer': 'https://aibooru.online/',
    'User-Agent': defaultExternalUserAgent,
  };

  static String normalizeRemoteUrl(String raw) {
    final trimmed = raw.trim();
    if (trimmed.startsWith('//')) return 'https:$trimmed';
    return trimmed;
  }

  static bool isPixivImageUrl(String url) {
    final host =
        Uri.tryParse(normalizeRemoteUrl(url))?.host.toLowerCase() ?? '';
    return host == 'pximg.net' || host.endsWith('.pximg.net');
  }

  static bool isPawchiveUrl(String url) {
    final host =
        Uri.tryParse(normalizeRemoteUrl(url))?.host.toLowerCase() ?? '';
    return host == 'pawchive.pw' || host.endsWith('.pawchive.pw');
  }

  static bool isAibooruUrl(String url) {
    final host =
        Uri.tryParse(normalizeRemoteUrl(url))?.host.toLowerCase() ?? '';
    return host == 'aibooru.online' ||
        host.endsWith('.aibooru.online') ||
        host == 'aibooru.download' ||
        host.endsWith('.aibooru.download');
  }

  /// 是否应先走 Pixiv Kotlin `media.fetch_image` 缓存代理（仅 `pximg.net`；外部来源与自定义请求头直走 Flutter 网络路径）。
  static bool shouldUseKotlinImageCache(
    String url, {
    Map<String, String>? headers,
  }) {
    final lower = normalizeRemoteUrl(url).toLowerCase();
    final isRemote =
        lower.startsWith('http://') || lower.startsWith('https://');
    if (!isRemote) return false;
    if (headers != null && headers.isNotEmpty) return false;
    // The Kotlin cache proxy hard-codes the Pixiv Referer and Pixiv network
    // client (image-host rewrite), so only Pixiv image hosts may use it;
    // external sources go through the Flutter path with their own headers.
    return isPixivImageUrl(url);
  }

  /// 返回给定 URL 与自定义请求头下实际生效的 HTTP 请求头（用于 Flutter 直连或失败回退）。
  static Map<String, String> effectiveNetworkHeadersFor(
    String url, {
    Map<String, String>? headers,
  }) {
    if (headers != null && headers.isNotEmpty) return headers;
    if (isPawchiveUrl(url)) return pawchiveHeaders;
    if (isAibooruUrl(url)) return aibooruHeaders;
    // Only Pixiv image hosts get Pixiv headers; other sources must declare
    // their own mediaHeaders (design D3) instead of borrowing Pixiv Referer.
    if (isPixivImageUrl(url)) return pixivHeaders;
    return const {};
  }

  /// 根据 `LayoutBuilder` 约束宽度与设备像素比计算物理像素 `cacheWidth`，
  /// 避免在卡片或头像容器中按原图尺寸解码。
  static int? computeCacheWidth(double logicalWidth, double devicePixelRatio) {
    if (!logicalWidth.isFinite ||
        logicalWidth <= 0 ||
        !devicePixelRatio.isFinite ||
        devicePixelRatio <= 0) {
      return null;
    }
    return (logicalWidth * devicePixelRatio).ceil();
  }

  @override
  State<PtiloAsyncImage> createState() => _PtiloAsyncImageState();
}

class _PtiloAsyncImageState extends State<PtiloAsyncImage> {
  String? _localPath;
  String? _thumbnailLocalPath;
  bool _loading = false;
  bool _kotlinCacheFailed = false;
  int _loadGeneration = 0;
  int _retryAttempt = 0;
  ImageProvider? _lastProvider;
  ImageProvider? _sizeProvider;
  ImageStream? _sizeStream;
  ImageStreamListener? _sizeListener;
  ValueListenable<double?>? _downloadProgress;

  String get _normalizedUrl => PtiloAsyncImage.normalizeRemoteUrl(widget.url);
  String get _normalizedThumbUrl =>
      PtiloAsyncImage.normalizeRemoteUrl(widget.thumbnailUrl ?? '');
  bool get _hasDistinctThumbnail =>
      _normalizedThumbUrl.isNotEmpty && _normalizedThumbUrl != _normalizedUrl;

  bool get _isBreezePictureUrl =>
      VenireBreezePictureUrl.isBreezePictureUrl(_normalizedUrl);

  bool get _hasRemoteUrl {
    final lower = _normalizedUrl.toLowerCase();
    return lower.startsWith('http://') || lower.startsWith('https://');
  }

  bool get _shouldUseKotlinCache =>
      widget.client?.isLiveKotlinDaemon == true &&
      PtiloAsyncImage.shouldUseKotlinImageCache(
        _normalizedUrl,
        headers: widget.headers,
      );

  /// 详情原图（非缩略图）不走 Kotlin 缓存时，Dart 侧带 headers 落盘，供 Rossi 复用。
  bool get _shouldUseDiskCache => _hasRemoteUrl && !_shouldUseKotlinCache;

  String get _cacheKey => _shouldUseKotlinCache
      ? _normalizedUrl
      : PtiloImageCacheCoordinator.externalKey(
          _normalizedUrl,
          _effectiveNetworkHeaders,
        );

  Map<String, String> get _effectiveNetworkHeaders =>
      PtiloAsyncImage.effectiveNetworkHeadersFor(
        _normalizedUrl,
        headers: widget.headers,
      );

  PtiloImageLoadPriority get _effectivePriority =>
      widget.priority ??
      (widget.isThumbnail
          ? PtiloImageLoadPriority.normal
          : PtiloImageLoadPriority.high);

  late VenireRequestScope _scope;
  bool _started = false;
  bool _visible = true;

  PtiloImageLoadPriority get _ceiling =>
      _visible ? _effectivePriority : PtiloImageLoadPriority.background;

  void _startRequests() {
    if (_started) _scope.dispose();
    _started = true;
    _scope = VenireRequestScope(ceiling: _ceiling);
    _kickoffLoad(fromBuildLifecycle: true);
    _resolveThumbnailPreview();
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _visible = TickerMode.valuesOf(context).enabled;
    if (!_started) {
      _startRequests();
    } else {
      _scope.ceiling = _ceiling;
    }
  }

  @override
  void didUpdateWidget(covariant PtiloAsyncImage oldWidget) {
    super.didUpdateWidget(oldWidget);
    final oldHeaders = oldWidget.headers;
    final newHeaders = widget.headers;
    final headersChanged = !mapEquals(
      (oldHeaders == null || oldHeaders.isEmpty) ? null : oldHeaders,
      (newHeaders == null || newHeaders.isEmpty) ? null : newHeaders,
    );
    if (PtiloAsyncImage.normalizeRemoteUrl(oldWidget.url) != _normalizedUrl ||
        PtiloAsyncImage.normalizeRemoteUrl(oldWidget.thumbnailUrl ?? '') !=
            _normalizedThumbUrl ||
        oldWidget.client != widget.client ||
        headersChanged) {
      _loadGeneration++;
      _localPath = null;
      _thumbnailLocalPath = null;
      _loading = false;
      _kotlinCacheFailed = false;
      _retryAttempt = 0;
      _lastProvider = null;
      _downloadProgress = null;
      _detachSizeObserver();
      _startRequests();
    } else {
      _scope.ceiling = _ceiling;
    }
  }

  @override
  void dispose() {
    _scope.dispose();
    _detachSizeObserver();
    super.dispose();
  }

  /// 只在未知画幅卡片需要时订阅一次 intrinsic size；拿到首帧后立即解绑。
  void _observeImageSize(ImageProvider provider) {
    final callback = widget.onImageSize;
    if (callback == null || provider == _sizeProvider) return;
    _detachSizeObserver();
    _sizeProvider = provider;
    final stream = provider.resolve(ImageConfiguration.empty);
    late final ImageStreamListener listener;
    listener = ImageStreamListener((info, _) {
      if (mounted) {
        callback(
          Size(info.image.width.toDouble(), info.image.height.toDouble()),
        );
      }
      _detachSizeObserver();
    }, onError: (_, _) => _detachSizeObserver());
    _sizeStream = stream;
    _sizeListener = listener;
    stream.addListener(listener);
  }

  void _detachSizeObserver() {
    final listener = _sizeListener;
    final stream = _sizeStream;
    if (listener != null && stream != null) {
      stream.removeListener(listener);
    }
    _sizeListener = null;
    _sizeStream = null;
    _sizeProvider = null;
  }

  void _resolveThumbnailPreview() {
    if (!_hasDistinctThumbnail || _localPath != null) return;
    final url = _normalizedThumbUrl;
    final client = widget.client;
    final cache = PtiloImageCacheCoordinator.instance;
    final gen = _loadGeneration;
    final load =
        client != null &&
            client.isLiveKotlinDaemon &&
            PtiloAsyncImage.shouldUseKotlinImageCache(
              url,
              headers: widget.headers,
            )
        ? cache.resolveToLocalPath(
            client,
            url,
            scope: _scope,
            priority: PtiloImageLoadPriority.high,
          )
        : cache.resolveWithHeaders(
            url,
            PtiloAsyncImage.effectiveNetworkHeadersFor(
              url,
              headers: widget.headers,
            ),
            scope: _scope,
            priority: PtiloImageLoadPriority.high,
            client: widget.client,
            isThumbnail: true,
          );
    load.then((path) {
      if (!mounted ||
          gen != _loadGeneration ||
          path == null ||
          _localPath != null) {
        return;
      }
      setState(() => _thumbnailLocalPath = path);
    });
  }

  Future<void> _kickoffLoad({bool fromBuildLifecycle = false}) async {
    if (_isBreezePictureUrl) {
      final generation = ++_loadGeneration;
      if (fromBuildLifecycle) {
        _loading = true;
        _kotlinCacheFailed = false;
      } else if (mounted) {
        setState(() {
          _loading = true;
          _kotlinCacheFailed = false;
        });
      }
      final path = await resolvePtiloBreezePictureUrl(_normalizedUrl);
      if (!mounted || generation != _loadGeneration) return;
      setState(() {
        _localPath = path;
        _loading = false;
        _kotlinCacheFailed = path == null;
      });
      return;
    }
    final useKotlin = _shouldUseKotlinCache;
    if (!useKotlin && !_shouldUseDiskCache) return;
    final url = _normalizedUrl;

    final cached = PtiloImageCacheCoordinator.instance.peekCachedPath(
      _cacheKey,
    );
    if (cached != null) {
      final generation = _loadGeneration;
      final key = _cacheKey;
      if (!PtiloImageCacheCoordinator.instance.isRecentlyVerified(key)) {
        unawaited(
          PtiloImageCacheCoordinator.instance.existingPath(key).then((path) {
            if (mounted &&
                generation == _loadGeneration &&
                path == null &&
                _localPath == cached) {
              _handleRetry();
            }
          }),
        );
      }
      if (fromBuildLifecycle) {
        _localPath = cached;
        _loading = false;
        _kotlinCacheFailed = false;
      } else if (mounted) {
        setState(() {
          _localPath = cached;
          _loading = false;
          _kotlinCacheFailed = false;
        });
      }
      return;
    }

    if (PtiloImageCacheCoordinator.instance.hasRecentFailure(_cacheKey)) {
      if (fromBuildLifecycle) {
        _localPath = null;
        _loading = false;
        _kotlinCacheFailed = true;
      } else if (mounted) {
        setState(() {
          _localPath = null;
          _loading = false;
          _kotlinCacheFailed = true;
        });
      }
      return;
    }

    final generation = ++_loadGeneration;
    final progressListenable = !widget.isThumbnail && !useKotlin
        ? PtiloImageCacheCoordinator.instance.progressListenableFor(_cacheKey)
        : null;
    if (fromBuildLifecycle) {
      _loading = true;
      _kotlinCacheFailed = false;
      _downloadProgress = progressListenable;
    } else if (mounted) {
      setState(() {
        _loading = true;
        _kotlinCacheFailed = false;
        _downloadProgress = progressListenable;
      });
    }

    // The scope caps demand to the current tile role. Keep the underlying
    // demand promotable when a carousel page becomes the selected page.
    final path = useKotlin
        ? await PtiloImageCacheCoordinator.instance.resolveToLocalPath(
            widget.client!,
            url,
            priority: PtiloImageLoadPriority.focused,
            scope: _scope,
          )
        : await PtiloImageCacheCoordinator.instance.resolveWithHeaders(
            url,
            _effectiveNetworkHeaders,
            priority: PtiloImageLoadPriority.focused,
            scope: _scope,
            client: widget.client,
            isThumbnail: widget.isThumbnail,
          );
    if (!mounted || generation != _loadGeneration) return;
    setState(() {
      _localPath = path;
      _loading = false;
      _kotlinCacheFailed = path == null;
      _downloadProgress = null;
    });
  }

  void _handleRetry() {
    PtiloImageCacheCoordinator.instance.evictUrl(_cacheKey);
    _lastProvider?.evict();
    setState(() {
      _loadGeneration++;
      _localPath = null;
      _loading = false;
      _kotlinCacheFailed = false;
      _retryAttempt++;
    });
    _kickoffLoad();
  }

  bool get _isAnimatedImageSource {
    bool hasAnimatedExt(String raw) {
      final path = (Uri.tryParse(raw)?.path ?? raw).toLowerCase();
      return path.endsWith('.gif') ||
          path.endsWith('.webp') ||
          path.endsWith('.apng');
    }

    if (_localPath != null && hasAnimatedExt(_localPath!)) return true;
    return hasAnimatedExt(_normalizedUrl);
  }

  ImageProvider _decodeProvider(
    BuildContext context,
    double logicalWidth,
    ImageProvider source, {
    required bool efficient,
  }) {
    // 非缩略图的动图原图跳过 ResizeImage，防止动图在详情画布被静态截断或重复重采样。
    if (!widget.isThumbnail && _isAnimatedImageSource) {
      return source;
    }
    final dpr =
        MediaQuery.maybeDevicePixelRatioOf(context) ??
        View.maybeOf(context)?.devicePixelRatio ??
        1.0;
    final width = PtiloAsyncImage.computeCacheWidth(
      logicalWidth,
      efficient ? math.min(dpr, 1.5) : dpr,
    );
    if (!efficient) {
      // 120 Hz 流畅模式下也对缩略图施加合理边长上限，避免超长图缩略图按详情级解码；
      // 详情/阅读器原图（!widget.isThumbnail）保持原上限不受影响。
      final maxEdge = widget.isThumbnail ? 1280 : 3072;
      return ResizeImage(
        source,
        width: math.min(width ?? maxEdge, maxEdge),
        height: maxEdge,
        policy: ResizeImagePolicy.fit,
      );
    }
    // Bound both dimensions: a narrow but very tall source can otherwise
    // still decode to a large bitmap. 'fit' preserves the source aspect ratio.
    const maxEdge = 768;
    return ResizeImage(
      source,
      width: math.min(width ?? maxEdge, maxEdge),
      height: maxEdge,
      policy: ResizeImagePolicy.fit,
    );
  }

  Widget _buildFallback(BuildContext context, {bool showRetry = false}) {
    final scheme = Theme.of(context).colorScheme;
    final top = widget.fallbackTopColor ?? scheme.surfaceContainerHigh;
    final bottom = widget.fallbackBottomColor ?? scheme.surfaceContainerHighest;
    return DecoratedBox(
      decoration: BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [top, bottom],
        ),
      ),
      child: Center(
        child: showRetry && widget.allowRetry
            ? IconButton.filledTonal(
                tooltip: t.ptilo.retry_loading_images,
                onPressed: _handleRetry,
                icon: const GlyphIcon(AppGlyphs.refresh, size: 18),
              )
            : _loading && widget.isThumbnail
            ? SizedBox(
                width: 24,
                height: 24,
                child: LoadingIndicatorM3E(
                  color: scheme.primary.withValues(alpha: 0.85),
                ),
              )
            : widget.fallbackIcon != null
            ? VenireAutoGlyphIcon.fromIconData(
                widget.fallbackIcon,
                size: 20,
                color: scheme.onSurfaceVariant.withValues(alpha: 0.42),
              )
            : const SizedBox.shrink(),
      ),
    );
  }

  Widget? _buildThumbnailUnderlay(BuildContext context) {
    if (!_hasDistinctThumbnail) return null;
    final thumbPath = _thumbnailLocalPath;
    if (thumbPath == null) return null;
    final thumbProvider = ResizeImage(
      FileImage(File(thumbPath)),
      width: 768,
      height: 768,
      policy: ResizeImagePolicy.fit,
    );
    return SizedBox.expand(
      child: Image(
        image: thumbProvider,
        key: const ValueKey('ptilo_async_image_thumbnail_underlay'),
        fit: widget.fit,
        gaplessPlayback: true,
        errorBuilder: (_, _, _) => _buildFallback(context),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final localPath = _localPath;
    if ((!_hasRemoteUrl && !_isBreezePictureUrl) ||
        (localPath == null &&
            (_shouldUseKotlinCache ||
                _shouldUseDiskCache ||
                _isBreezePictureUrl) &&
            !_kotlinCacheFailed) ||
        (_isBreezePictureUrl && localPath == null)) {
      // 详情原图：下载期间联动字节进度（若可用）渲染公共加载边框与进度指示器；关闭边框时回退右下角进度角标。
      final base = _buildThumbnailUnderlay(context) ?? _buildFallback(context);
      if (!_loading || widget.isThumbnail) return base;

      final progressListenable = _downloadProgress;
      if (progressListenable == null) {
        return VenireImageLoadFrame(showBadgeWhenDisabled: true, child: base);
      }
      return ValueListenableBuilder<double?>(
        valueListenable: progressListenable,
        child: base,
        builder: (context, progress, child) => VenireImageLoadFrame(
          showBadgeWhenDisabled: true,
          progress: progress,
          child: child,
        ),
      );
    }

    final efficient =
        widget.isThumbnail && PtiloPerformanceHost.efficientOf(context);
    final ImageProvider<Object> source = localPath != null
        ? FileImage(File(localPath))
        : NetworkImage(_normalizedUrl, headers: _effectiveNetworkHeaders);
    final thumbUnderlay = _buildThumbnailUnderlay(context);
    Widget imageForWidth(BuildContext context, double logicalWidth) {
      final provider = _lastProvider = _decodeProvider(
        context,
        logicalWidth,
        source,
        efficient: efficient,
      );
      _observeImageSize(provider);
      final useZeroSaveLayerFade =
          thumbUnderlay == null && localPath != null && !efficient;
      if (useZeroSaveLayerFade) {
        return _PtiloFadeInImage(
          key: _retryAttempt == 0
              ? null
              : ValueKey((_normalizedUrl, _retryAttempt)),
          image: provider,
          fit: widget.fit,
          fallback: _buildFallback(context),
          errorBuilder: (_, _, _) => _buildFallback(context, showRetry: true),
        );
      }
      return Image(
        image: provider,
        key: _retryAttempt == 0
            ? null
            : ValueKey((_normalizedUrl, _retryAttempt)),
        fit: widget.fit,
        gaplessPlayback: false,
        // A placeholder needs the first decoded frame, not every network
        // chunk progress event (which would rebuild each scrolling tile).
        frameBuilder: (context, child, frame, wasSynchronouslyLoaded) {
          if (wasSynchronouslyLoaded) return child;
          if (thumbUnderlay != null) {
            return _PtiloUnderlayReveal(
              underlay: thumbUnderlay,
              loaded: frame != null,
              child: child,
            );
          }
          return frame == null ? _buildFallback(context) : child;
        },
        // 仅详情原图走网络时订阅字节进度；瀑布流缩略图保持只看首帧。
        loadingBuilder: (!widget.isThumbnail && localPath == null)
            ? (context, child, event) {
                if (event == null) return child;
                final total = event.expectedTotalBytes;
                final progress = (total == null || total <= 0)
                    ? null
                    : event.cumulativeBytesLoaded / total;
                return VenireImageLoadFrame(
                  showBadgeWhenDisabled: true,
                  progress: progress,
                  child: child,
                );
              }
            : null,
        errorBuilder: (_, _, _) =>
            thumbUnderlay ?? _buildFallback(context, showRetry: true),
      );
    }

    final decodeWidth = widget.decodeLogicalWidth;
    return decodeWidth != null
        ? imageForWidth(context, decodeWidth)
        : LayoutBuilder(
            builder: (context, constraints) =>
                imageForWidth(context, constraints.maxWidth),
          );
  }
}

/// 通过 `Image(opacity: ...)` 直接走 GPU alpha 混合完成淡入，避免 `AnimatedOpacity` 引发 `saveLayer`。
class _PtiloFadeInImage extends StatefulWidget {
  const _PtiloFadeInImage({
    super.key,
    required this.image,
    required this.fit,
    required this.fallback,
    required this.errorBuilder,
  });

  final ImageProvider image;
  final BoxFit fit;
  final Widget fallback;
  final ImageErrorWidgetBuilder errorBuilder;

  @override
  State<_PtiloFadeInImage> createState() => _PtiloFadeInImageState();
}

class _PtiloFadeInImageState extends State<_PtiloFadeInImage>
    with SingleTickerProviderStateMixin {
  late final AnimationController _controller = AnimationController(
    vsync: this,
    value: 0.0,
  );
  late final CurvedAnimation _opacity = CurvedAnimation(
    parent: _controller,
    curve: Curves.easeOut,
  );
  bool _fadedIn = false;

  @override
  void didUpdateWidget(covariant _PtiloFadeInImage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.image != widget.image) {
      _fadedIn = false;
      _controller.value = 0.0;
    }
  }

  @override
  void dispose() {
    _opacity.dispose();
    _controller.dispose();
    super.dispose();
  }

  void _startFadeIn(BuildContext context) {
    if (_fadedIn) return;
    _fadedIn = true;
    final motion = VenireMotionTheme.of(context);
    final duration = motion.effectiveEffects(context);
    _opacity.curve = motion.effectsCurve;
    if (duration <= Duration.zero) {
      _controller.value = 1.0;
    } else {
      _controller.duration = duration;
      unawaited(_controller.forward(from: 0.0));
    }
  }

  @override
  Widget build(BuildContext context) {
    return Image(
      image: widget.image,
      fit: widget.fit,
      opacity: _opacity,
      gaplessPlayback: false,
      frameBuilder: (context, child, frame, wasSynchronouslyLoaded) {
        if (wasSynchronouslyLoaded) {
          if (!_fadedIn) {
            _fadedIn = true;
            _controller.value = 1.0;
          }
          return child;
        }
        if (frame == null) return widget.fallback;
        _startFadeIn(context);
        return child;
      },
      errorBuilder: widget.errorBuilder,
    );
  }
}

/// 淡入完成后自动卸载缩略图占位层，避免在详情页持续持有双份纹理。
class _PtiloUnderlayReveal extends StatefulWidget {
  const _PtiloUnderlayReveal({
    required this.underlay,
    required this.loaded,
    required this.child,
  });

  final Widget underlay;
  final bool loaded;
  final Widget child;

  @override
  State<_PtiloUnderlayReveal> createState() => _PtiloUnderlayRevealState();
}

class _PtiloUnderlayRevealState extends State<_PtiloUnderlayReveal> {
  bool _underlayRemoved = false;

  @override
  void didUpdateWidget(covariant _PtiloUnderlayReveal oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!widget.loaded && _underlayRemoved) {
      _underlayRemoved = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_underlayRemoved && widget.loaded) {
      return widget.child;
    }
    return Stack(
      fit: StackFit.expand,
      children: [
        widget.underlay,
        AnimatedOpacity(
          opacity: widget.loaded ? 1.0 : 0.0,
          duration: context
              .venireMotionRole(VenireMotionRole.microEffect)
              .duration,
          curve: context.venireMotionRole(VenireMotionRole.microEffect).curve,
          onEnd: () {
            if (widget.loaded && !_underlayRemoved && mounted) {
              setState(() => _underlayRemoved = true);
            }
          },
          child: widget.child,
        ),
      ],
    );
  }
}

/// 圆形画师头像：优先加载真实头像，缺失时回退首字徽标。
class PtiloAvatarImage extends StatelessWidget {
  const PtiloAvatarImage({
    super.key,
    required this.url,
    required this.name,
    required this.client,
    this.size = 24,
    this.backgroundColor,
    this.foregroundColor,
  });

  final String url;
  final String name;
  final PtiloCoreClient? client;
  final double size;
  final Color? backgroundColor;
  final Color? foregroundColor;

  @override
  Widget build(BuildContext context) {
    final bg =
        backgroundColor ?? Theme.of(context).colorScheme.primaryContainer;
    return VenireCreatorAvatar(
      name: name,
      imageUrl: url,
      size: size,
      backgroundColor: backgroundColor,
      foregroundColor: foregroundColor,
      imageBuilder: (context, resolvedUrl, resolvedSize) => PtiloAsyncImage(
        url: resolvedUrl,
        isThumbnail: true,
        client: client,
        fit: BoxFit.cover,
        fallbackTopColor: bg,
        fallbackBottomColor: bg,
      ),
    );
  }
}
