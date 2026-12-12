import 'dart:async';
import 'dart:collection';
import 'dart:io';
import 'dart:math' as math;

import 'package:flutter/foundation.dart' show mapEquals;
import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_performance.dart';

/// 全局图片缓存协调器：
/// - 在连接纯血 Kotlin 守护进程时，通过 `media.fetch_image` 复用 Ptilo 的
///   `PixivNetworkFactory.createImageClient`（含 ECH / DirectSocket / Referer / 磁盘缓存），
///   落盘后用 `Image.file` 直接渲染；
/// - 具备内存路径映射与并发请求去重，避免瀑布流重复拉取同一 URL。
final class PtiloImageCacheCoordinator {
  PtiloImageCacheCoordinator._();

  static final PtiloImageCacheCoordinator instance =
      PtiloImageCacheCoordinator._();

  static const Duration _failureCooldown = Duration(seconds: 60);
  static const _maxMetadataEntries = 4096;
  static const _maxConcurrentLoads = 8;
  final _pathByUrl = LinkedHashMap<String, String>();
  final Map<String, Future<String?>> _inFlight = {};
  final _failedAtByUrl = LinkedHashMap<String, DateTime>();
  int _activeLoads = 0;
  final List<Completer<void>> _loadWaiters = [];
  HttpClient? _sharedHttpClient;

  HttpClient _httpClient() => _sharedHttpClient ??= (HttpClient()
    ..connectionTimeout = const Duration(seconds: 15)
    ..idleTimeout = const Duration(seconds: 15)
    ..maxConnectionsPerHost = _maxConcurrentLoads);

  /// LIFO 并发闸门：滚动瀑布流或连开多个气泡时限制并发解码/网络风暴，
  /// 优先服务最新进入视口的图片请求。
  Future<T> _withLoadSlot<T>(Future<T> Function() run) async {
    if (_activeLoads >= _maxConcurrentLoads) {
      final waiter = Completer<void>();
      _loadWaiters.add(waiter);
      await waiter.future;
    }
    _activeLoads++;
    try {
      return await run();
    } finally {
      _activeLoads--;
      if (_loadWaiters.isNotEmpty) {
        _loadWaiters.removeLast().complete();
      }
    }
  }

  void _remember<T>(LinkedHashMap<String, T> cache, String url, T value) {
    cache.remove(url);
    cache[url] = value;
    if (cache.length > _maxMetadataEntries) cache.remove(cache.keys.first);
  }

  String? peekCachedPath(String url) {
    final trimmed = url.trim();
    if (trimmed.isEmpty) return null;
    // Trust in-memory map on UI thread to avoid synchronous stat() jank during
    // masonry scrolling; missing files are evicted lazily in Image.file errorBuilder.
    final path = _pathByUrl.remove(trimmed);
    if (path != null) _pathByUrl[trimmed] = path;
    return path;
  }

  bool hasRecentFailure(String url) {
    final trimmed = url.trim();
    if (trimmed.isEmpty) return false;
    final failedAt = _failedAtByUrl[trimmed];
    if (failedAt == null) return false;
    if (DateTime.now().difference(failedAt) >= _failureCooldown) {
      _failedAtByUrl.remove(trimmed);
      return false;
    }
    return true;
  }

  Future<String?> resolveToLocalPath(PtiloCoreClient client, String url) {
    final trimmed = url.trim();
    if (trimmed.isEmpty) return Future.value(null);
    final existing = peekCachedPath(trimmed);
    if (existing != null) return Future.value(existing);
    if (hasRecentFailure(trimmed)) return Future.value(null);

    final active = _inFlight[trimmed];
    if (active != null) return active;

    late final Future<String?> future;
    future = () async {
      try {
        return await _withLoadSlot(() async {
          final cached = await client.fetchImageToCache(trimmed);
          if (cached.path.isNotEmpty && await File(cached.path).exists()) {
            _failedAtByUrl.remove(trimmed);
            _remember(_pathByUrl, trimmed, cached.path);
            return cached.path;
          }
          _remember(_failedAtByUrl, trimmed, DateTime.now());
          return null;
        });
      } catch (_) {
        _remember(_failedAtByUrl, trimmed, DateTime.now());
        return null;
      } finally {
        if (identical(_inFlight[trimmed], future)) {
          _inFlight.remove(trimmed);
        }
      }
    }();
    _inFlight[trimmed] = future;
    return future;
  }

  /// 外部来源（自定义 headers / 非 pximg）原图：Dart 侧带 headers 下载落盘，
  /// 登记进同一 `_pathByUrl`，让 Rossi resolver 能直接复用已加载的原图。
  Future<String?> resolveWithHeaders(String url, Map<String, String> headers) {
    final trimmed = url.trim();
    if (trimmed.isEmpty) return Future.value(null);
    final existing = peekCachedPath(trimmed);
    if (existing != null) return Future.value(existing);
    if (hasRecentFailure(trimmed)) return Future.value(null);
    final active = _inFlight[trimmed];
    if (active != null) return active;

    late final Future<String?> future;
    future = () async {
      try {
        return await _withLoadSlot(() async {
          final dir = Directory(
            '${Directory.systemTemp.path}${Platform.pathSeparator}ptilo-image-cache',
          );
          if (!await dir.exists()) await dir.create(recursive: true);
          final file = File(
            '${dir.path}${Platform.pathSeparator}${_fnv1a64(trimmed)}${_extensionOf(trimmed)}',
          );
          if (await file.exists() && await file.length() > 0) {
            _failedAtByUrl.remove(trimmed);
            _remember(_pathByUrl, trimmed, file.path);
            return file.path;
          }
          final client = _httpClient();
          final request = await client.getUrl(Uri.parse(trimmed));
          headers.forEach(request.headers.set);
          final response = await request.close();
          if (response.statusCode < 200 || response.statusCode >= 300) {
            await response.drain<void>();
            _remember(_failedAtByUrl, trimmed, DateTime.now());
            return null;
          }
          final tmp = File('${file.path}.part');
          final sink = tmp.openWrite();
          await response.pipe(sink);
          if (await tmp.length() == 0) {
            await tmp.delete();
            _remember(_failedAtByUrl, trimmed, DateTime.now());
            return null;
          }
          await tmp.rename(file.path);
          _failedAtByUrl.remove(trimmed);
          _remember(_pathByUrl, trimmed, file.path);
          return file.path;
        });
      } catch (_) {
        _remember(_failedAtByUrl, trimmed, DateTime.now());
        return null;
      } finally {
        if (identical(_inFlight[trimmed], future)) _inFlight.remove(trimmed);
      }
    }();
    _inFlight[trimmed] = future;
    return future;
  }

  static String _fnv1a64(String input) {
    var hash = 0xcbf29ce484222325;
    for (final unit in input.codeUnits) {
      hash ^= unit;
      hash = (hash * 0x100000001b3) & 0xFFFFFFFFFFFFFFFF;
    }
    return hash.toUnsigned(64).toRadixString(16).padLeft(16, '0');
  }

  static String _extensionOf(String url) {
    final path = Uri.tryParse(url)?.path.toLowerCase() ?? '';
    for (final ext in const ['.jpg', '.jpeg', '.png', '.gif', '.webp', '.avif']) {
      if (path.endsWith(ext)) return ext;
    }
    return '.img';
  }

  void evictUrl(String url) {
    final trimmed = url.trim();
    _pathByUrl.remove(trimmed);
    _failedAtByUrl.remove(trimmed);
  }

  void clearFailures() {
    _failedAtByUrl.clear();
  }

  @visibleForTesting
  void resetForTest() {
    _pathByUrl.clear();
    _inFlight.clear();
    _failedAtByUrl.clear();
    _activeLoads = 0;
    while (_loadWaiters.isNotEmpty) {
      final waiter = _loadWaiters.removeLast();
      if (!waiter.isCompleted) waiter.complete();
    }
    _sharedHttpClient?.close(force: true);
    _sharedHttpClient = null;
  }
}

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

  static const Map<String, String> pixivHeaders = {
    'Referer': 'https://app-api.pixiv.net/',
    'User-Agent': 'PixivAndroidApp/5.0.234 (Android 11; Pixel 5)',
  };

  static const Map<String, String> pawchiveHeaders = {
    'Referer': 'https://pawchive.pw/',
    'User-Agent': 'Prisma/4.2.4-beta.2 Flutter local booru browser',
  };

  static bool isPixivImageUrl(String url) {
    final host = Uri.tryParse(url.trim())?.host.toLowerCase() ?? '';
    return host == 'pximg.net' || host.endsWith('.pximg.net');
  }

  static bool isPawchiveUrl(String url) {
    final host = Uri.tryParse(url.trim())?.host.toLowerCase() ?? '';
    return host == 'pawchive.pw' || host.endsWith('.pawchive.pw');
  }

  /// 是否应先走 Pixiv Kotlin `media.fetch_image` 缓存代理（仅 `pximg.net`；外部来源与自定义请求头直走 Flutter 网络路径）。
  static bool shouldUseKotlinImageCache(
    String url, {
    Map<String, String>? headers,
  }) {
    final lower = url.trim().toLowerCase();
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

  String get _normalizedUrl => widget.url.trim();
  String get _normalizedThumbUrl => (widget.thumbnailUrl ?? '').trim();
  bool get _hasDistinctThumbnail =>
      _normalizedThumbUrl.isNotEmpty && _normalizedThumbUrl != _normalizedUrl;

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
  bool get _shouldUseDiskCache =>
      !widget.isThumbnail && _hasRemoteUrl && !_shouldUseKotlinCache;

  Map<String, String> get _effectiveNetworkHeaders =>
      PtiloAsyncImage.effectiveNetworkHeadersFor(
        _normalizedUrl,
        headers: widget.headers,
      );

  @override
  void initState() {
    super.initState();
    _resolveThumbnailPreview(fromBuildLifecycle: true);
    _kickoffLoad(fromBuildLifecycle: true);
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
    if (oldWidget.url.trim() != _normalizedUrl ||
        (oldWidget.thumbnailUrl ?? '').trim() != _normalizedThumbUrl ||
        oldWidget.client != widget.client ||
        headersChanged) {
      _loadGeneration++;
      _localPath = null;
      _thumbnailLocalPath = null;
      _loading = false;
      _kotlinCacheFailed = false;
      _retryAttempt = 0;
      _lastProvider = null;
      _resolveThumbnailPreview(fromBuildLifecycle: true);
      _kickoffLoad(fromBuildLifecycle: true);
    }
  }

  void _resolveThumbnailPreview({bool fromBuildLifecycle = false}) {
    if (!_hasDistinctThumbnail) return;
    final thumbUrl = _normalizedThumbUrl;
    final cached = PtiloImageCacheCoordinator.instance.peekCachedPath(thumbUrl);
    if (cached != null) {
      if (fromBuildLifecycle) {
        _thumbnailLocalPath = cached;
      } else if (mounted) {
        setState(() => _thumbnailLocalPath = cached);
      }
      return;
    }
    final client = widget.client;
    if (client == null || !client.isLiveKotlinDaemon) return;
    if (!PtiloAsyncImage.shouldUseKotlinImageCache(thumbUrl, headers: widget.headers)) {
      return;
    }
    final gen = _loadGeneration;
    PtiloImageCacheCoordinator.instance.resolveToLocalPath(client, thumbUrl).then((path) {
      if (!mounted || gen != _loadGeneration || path == null) return;
      if (_localPath != null) return;
      setState(() => _thumbnailLocalPath = path);
    });
  }

  Future<void> _kickoffLoad({bool fromBuildLifecycle = false}) async {
    final useKotlin = _shouldUseKotlinCache;
    if (!useKotlin && !_shouldUseDiskCache) return;
    final url = _normalizedUrl;

    final cached = PtiloImageCacheCoordinator.instance.peekCachedPath(url);
    if (cached != null) {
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

    if (PtiloImageCacheCoordinator.instance.hasRecentFailure(url)) {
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
    if (fromBuildLifecycle) {
      _loading = true;
      _kotlinCacheFailed = false;
    } else if (mounted) {
      setState(() {
        _loading = true;
        _kotlinCacheFailed = false;
      });
    }

    final path = useKotlin
        ? await PtiloImageCacheCoordinator.instance.resolveToLocalPath(
            widget.client!,
            url,
          )
        : await PtiloImageCacheCoordinator.instance.resolveWithHeaders(
            url,
            _effectiveNetworkHeaders,
          );
    if (!mounted || generation != _loadGeneration) return;
    setState(() {
      _localPath = path;
      _loading = false;
      _kotlinCacheFailed = path == null;
    });
  }

  void _handleRetry() {
    final url = _normalizedUrl;
    PtiloImageCacheCoordinator.instance.evictUrl(url);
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

  ImageProvider _decodeProvider(
    BuildContext context,
    double logicalWidth,
    ImageProvider source, {
    required bool efficient,
  }) {
    final dpr =
        MediaQuery.maybeDevicePixelRatioOf(context) ??
        View.maybeOf(context)?.devicePixelRatio ??
        1.0;
    final width = PtiloAsyncImage.computeCacheWidth(
      logicalWidth,
      efficient ? math.min(dpr, 1.5) : dpr,
    );
    if (!efficient) {
      // Bound both dimensions even for detail images so ultra-tall strips
      // cannot decode into multi-hundred-MB bitmaps.
      const maxDetailEdge = 3072;
      return ResizeImage(
        source,
        width: math.min(width ?? maxDetailEdge, maxDetailEdge),
        height: maxDetailEdge,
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
            : _loading
            ? SizedBox(
                width: 24,
                height: 24,
                child: LoadingIndicatorM3E(
                  color: scheme.primary.withValues(alpha: 0.85),
                ),
              )
            : widget.fallbackIcon != null
            ? VenireAutoGlyphIcon.fromIconData(widget.fallbackIcon, size: 20, color: scheme.onSurfaceVariant.withValues(alpha: 0.42))
            : const SizedBox.shrink(),
      ),
    );
  }

  Widget? _buildThumbnailUnderlay(BuildContext context, {bool showBadge = false}) {
    if (!_hasDistinctThumbnail) return null;
    final thumbPath = _thumbnailLocalPath;
    final ImageProvider<Object>? thumbProvider = thumbPath != null
        ? FileImage(File(thumbPath))
        : (!_shouldUseKotlinCache
            ? NetworkImage(
                _normalizedThumbUrl,
                headers: PtiloAsyncImage.effectiveNetworkHeadersFor(
                  _normalizedThumbUrl,
                  headers: widget.headers,
                ),
              )
            : null);
    if (thumbProvider == null) return null;
    return Stack(
      fit: StackFit.expand,
      children: [
        Image(
          image: thumbProvider,
          key: const ValueKey('ptilo_async_image_thumbnail_underlay'),
          fit: widget.fit,
          gaplessPlayback: true,
          errorBuilder: (_, _, _) => _buildFallback(context),
        ),
        if (showBadge)
          Positioned(
            right: 12,
            bottom: 12,
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
              decoration: BoxDecoration(
                color: Colors.black.withValues(alpha: 0.52),
                borderRadius: BorderRadius.circular(999),
              ),
              child: const SizedBox(
                width: 16,
                height: 16,
                child: LoadingIndicatorM3E(color: Colors.white),
              ),
            ),
          ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    final frameConfig = VenireImageLoadFrameScope.of(context);
    final localPath = _localPath;
    if (!_hasRemoteUrl ||
        (localPath == null &&
            (_shouldUseKotlinCache || _shouldUseDiskCache) &&
            !_kotlinCacheFailed)) {
      // 详情原图：Kotlin 缓存下载期间若启用了边框动效则用公共边框动效替代角标（无字节进度 → 循环）。
      final showFrame = !widget.isThumbnail && _loading && frameConfig.enabled;
      final thumb = _buildThumbnailUnderlay(
        context,
        showBadge: _loading && !showFrame,
      );
      final base = thumb ?? _buildFallback(context);
      return showFrame ? VenireImageLoadFrame(child: base) : base;
    }

    final efficient =
        widget.isThumbnail && PtiloPerformanceHost.efficientOf(context);
    final ImageProvider<Object> source = localPath != null
        ? FileImage(File(localPath))
        : NetworkImage(_normalizedUrl, headers: _effectiveNetworkHeaders);
    final thumbUnderlay = _buildThumbnailUnderlay(context, showBadge: false);
    Widget imageForWidth(BuildContext context, double logicalWidth) {
      final provider = _lastProvider = _decodeProvider(
        context,
        logicalWidth,
        source,
        efficient: efficient,
      );
      return Image(
        image: provider,
        key: _retryAttempt == 0
            ? null
            : ValueKey((_normalizedUrl, _retryAttempt)),
        fit: widget.fit,
        gaplessPlayback: true,
        // A placeholder needs the first decoded frame, not every network
        // chunk progress event (which would rebuild each scrolling tile).
        frameBuilder: (context, child, frame, wasSynchronouslyLoaded) {
          if (wasSynchronouslyLoaded) return child;
          final motion = VenireMotionTheme.of(context);
          if (thumbUnderlay != null) {
            return _PtiloUnderlayReveal(
              underlay: thumbUnderlay,
              loaded: frame != null,
              child: child,
            );
          }
          if (localPath == null || efficient) {
            return frame == null ? _buildFallback(context) : child;
          }
          return AnimatedOpacity(
            opacity: frame == null ? 0.0 : 1.0,
            duration: motion.effectiveEffects(context),
            curve: motion.effectsCurve,
            child: child,
          );
        },
        // 仅详情原图走网络且启用了边框动效时订阅字节进度；瀑布流缩略图保持只看首帧。
        loadingBuilder:
            (!widget.isThumbnail && localPath == null && frameConfig.enabled)
            ? (context, child, event) {
                if (event == null) return child;
                final total = event.expectedTotalBytes;
                return VenireImageLoadFrame(
                  progress: (total == null || total <= 0)
                      ? null
                      : event.cumulativeBytesLoaded / total,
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
          duration: const Duration(milliseconds: 220),
          curve: Curves.easeOutCubic,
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
