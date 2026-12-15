import 'dart:async';
import 'dart:collection';
import 'dart:convert';
import 'dart:io';

import 'package:crypto/crypto.dart';

import 'ptilo_content_cache.dart';

import 'dart:math' as math;

import 'package:flutter/foundation.dart' show ValueListenable, mapEquals;
import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_performance.dart';

/// 图片加载调度优先级：
/// - [normal]：瀑布流缩略图 / 相关推荐 / 头像（LIFO，优先响应最新滚入视口的卡片）；
/// - [high]：详情页非当前页原图（FIFO，保证按页码顺序加载且优先于缩略图）；
/// - [focused]：详情页当前聚焦页原图（最高优先级 FIFO + 2 个独立快车道槽位，绝不被背景列表阻塞）。
enum PtiloImageLoadPriority { normal, high, focused }

final class _PtiloLoadWaiter {
  _PtiloLoadWaiter({required this.url, required this.priority});

  final String url;
  PtiloImageLoadPriority priority;
  final Completer<void> completer = Completer<void>();
}

/// 全局图片缓存协调器：
/// - 在连接纯血 Kotlin 守护进程时，通过 `media.fetch_image` 复用 Ptilo 的
///   `PixivNetworkFactory.createImageClient`（含 ECH / DirectSocket / Referer / 磁盘缓存），
///   落盘后用 `Image.file` 直接渲染；
/// - 具备内存路径映射、并发请求去重与分级优先级队列（详情聚焦页 FIFO 快车道 > 详情分页 FIFO > 瀑布流缩略图 LIFO）。
final class PtiloImageCacheCoordinator {
  PtiloImageCacheCoordinator._();

  static final PtiloImageCacheCoordinator instance =
      PtiloImageCacheCoordinator._();

  static const Duration _failureCooldown = Duration(seconds: 60);
  static const _maxMetadataEntries = 4096;
  static const _maxConcurrentLoads = 8;
  static const _maxFocusedConcurrentLoads = _maxConcurrentLoads + 2;
  final _paths = PtiloContentCache<String, String>(
    capacity: _maxMetadataEntries,
  );
  static String get externalDirectory =>
      '${Directory.systemTemp.path}${Platform.pathSeparator}ptilo-image-cache';

  static String externalKey(String url, Map<String, String> headers) {
    final sorted = SplayTreeMap<String, String>();
    headers.forEach((key, value) => sorted[key.toLowerCase()] = value);
    return sha256
        .convert(utf8.encode(jsonEncode([url.trim(), sorted])))
        .toString();
  }

  final Map<String, ValueNotifier<double?>> _progressByUrl = {};
  final _failedAtByUrl = LinkedHashMap<String, DateTime>();

  /// 返回指定 URL 当前下载进度的只读监听源（0.0..1.0，未知总字节数时为 null）。
  ValueListenable<double?> progressListenableFor(String url) {
    final trimmed = url.trim();
    return _progressByUrl.putIfAbsent(
      trimmed,
      () => ValueNotifier<double?>(null),
    );
  }

  int _activeLoads = 0;
  final Queue<_PtiloLoadWaiter> _focusedWaiters = Queue<_PtiloLoadWaiter>();
  final Queue<_PtiloLoadWaiter> _highWaiters = Queue<_PtiloLoadWaiter>();
  final Queue<_PtiloLoadWaiter> _normalWaiters = Queue<_PtiloLoadWaiter>();
  final Map<String, _PtiloLoadWaiter> _pendingWaiterByUrl = {};
  HttpClient? _sharedHttpClient;

  HttpClient _httpClient() => _sharedHttpClient ??= (HttpClient()
    ..connectionTimeout = const Duration(seconds: 15)
    ..idleTimeout = const Duration(seconds: 15)
    ..maxConnectionsPerHost = _maxFocusedConcurrentLoads);

  Queue<_PtiloLoadWaiter> _queueFor(PtiloImageLoadPriority priority) =>
      switch (priority) {
        PtiloImageLoadPriority.focused => _focusedWaiters,
        PtiloImageLoadPriority.high => _highWaiters,
        PtiloImageLoadPriority.normal => _normalWaiters,
      };

  /// 若指定 URL 仍在低优先级等待队列中，将其提升至更高优先级（若为 focused 且快车道有空位则立即唤醒）。
  void promoteUrl(String url, PtiloImageLoadPriority priority) {
    final trimmed = url.trim();
    if (trimmed.isEmpty) return;
    final waiter = _pendingWaiterByUrl[trimmed];
    if (waiter == null || waiter.completer.isCompleted) return;
    if (priority.index <= waiter.priority.index) return;
    _queueFor(waiter.priority).remove(waiter);
    waiter.priority = priority;
    if (priority == PtiloImageLoadPriority.focused &&
        _activeLoads < _maxFocusedConcurrentLoads) {
      _pendingWaiterByUrl.remove(trimmed);
      _activeLoads++;
      waiter.completer.complete();
      return;
    }
    _queueFor(priority).addLast(waiter);
  }

  Future<void> _acquireLoadSlot(
    String url,
    PtiloImageLoadPriority priority,
  ) async {
    final limit = priority == PtiloImageLoadPriority.focused
        ? _maxFocusedConcurrentLoads
        : _maxConcurrentLoads;
    if (_activeLoads < limit) {
      _activeLoads++;
      return;
    }
    final waiter = _PtiloLoadWaiter(url: url, priority: priority);
    _queueFor(priority).addLast(waiter);
    _pendingWaiterByUrl[url] = waiter;
    await waiter.completer.future;
  }

  void _releaseLoadSlot() {
    while (_focusedWaiters.isNotEmpty &&
        _activeLoads <= _maxFocusedConcurrentLoads) {
      final next = _focusedWaiters.removeFirst();
      _pendingWaiterByUrl.remove(next.url);
      if (!next.completer.isCompleted) {
        next.completer.complete();
        return;
      }
    }
    if (_activeLoads <= _maxConcurrentLoads) {
      while (_highWaiters.isNotEmpty) {
        final next = _highWaiters.removeFirst();
        _pendingWaiterByUrl.remove(next.url);
        if (!next.completer.isCompleted) {
          next.completer.complete();
          return;
        }
      }
      while (_normalWaiters.isNotEmpty) {
        final next = _normalWaiters.removeLast();
        _pendingWaiterByUrl.remove(next.url);
        if (!next.completer.isCompleted) {
          next.completer.complete();
          return;
        }
      }
    }
    _activeLoads = math.max(0, _activeLoads - 1);
  }

  /// 分级并发闸门：详情聚焦页（FIFO + 快车道）优先于详情其他分页（FIFO），
  /// 两者均优先于瀑布流/缩略图（LIFO），避免进入详情页时第 1 页被后续页和缩略图饿死。
  Future<T> _withLoadSlot<T>(
    String url,
    PtiloImageLoadPriority priority,
    Future<T> Function() run,
  ) async {
    await _acquireLoadSlot(url, priority);
    try {
      return await run();
    } finally {
      _releaseLoadSlot();
    }
  }

  void _remember<T>(LinkedHashMap<String, T> cache, String url, T value) {
    cache.remove(url);
    cache[url] = value;
    if (cache.length > _maxMetadataEntries) cache.remove(cache.keys.first);
  }

  String? peekCachedPath(String key) => _paths.peek(key.trim());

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

  Future<String?> existingPath(String key) async {
    final path = peekCachedPath(key);
    if (path != null) {
      if (await File(path).exists()) return path;
      if (peekCachedPath(key) == path) _paths.evict(key);
    }
    return null;
  }

  Future<String?> _resolve(
    String key,
    PtiloImageLoadPriority priority,
    Future<String?> Function() load,
  ) async {
    if (peekCachedPath(key) != null) {
      final path = await existingPath(key);
      if (path != null) return path;
    }
    if (hasRecentFailure(key)) return null;
    promoteUrl(key, priority);
    return _paths.resolve(key, () async {
      try {
        final result = await _withLoadSlot(key, priority, load);
        if (result != null) {
          _failedAtByUrl.remove(key);
          return result;
        }
      } catch (_) {
        // Leave the fallback provider available when disk or network fails.
      } finally {
        _progressByUrl.remove(key);
      }
      _remember(_failedAtByUrl, key, DateTime.now());
      return null;
    });
  }

  Future<String?> resolveToLocalPath(
    PtiloCoreClient client,
    String url, {
    PtiloImageLoadPriority priority = PtiloImageLoadPriority.normal,
  }) {
    final trimmed = url.trim();
    if (trimmed.isEmpty) return Future.value(null);
    return _resolve(trimmed, priority, () async {
      final cached = await client.fetchImageToCache(trimmed);
      return cached.path.isNotEmpty && await File(cached.path).exists()
          ? cached.path
          : null;
    });
  }

  Future<String?> resolveWithHeaders(
    String url,
    Map<String, String> headers, {
    PtiloImageLoadPriority priority = PtiloImageLoadPriority.normal,
  }) {
    final trimmed = url.trim();
    if (trimmed.isEmpty) return Future.value(null);
    final key = externalKey(trimmed, headers);
    return _resolve(key, priority, () async {
      final dir = _externalDirectory();
      await dir.create(recursive: true);
      final file = File(
        '${dir.path}${Platform.pathSeparator}$key${_extensionOf(trimmed)}',
      );
      if (await file.exists() && await file.length() > 0) {
        return file.path;
      }
      final client = _httpClient();
      final request = await client.getUrl(Uri.parse(trimmed));
      var hasUserAgent = false;
      var hasAccept = false;
      headers.forEach((k, v) {
        final lower = k.toLowerCase();
        if (lower == 'user-agent') hasUserAgent = true;
        if (lower == 'accept') hasAccept = true;
        request.headers.set(k, v);
      });
      if (!hasUserAgent) {
        request.headers.set(
          HttpHeaders.userAgentHeader,
          PtiloAsyncImage.defaultExternalUserAgent,
        );
      }
      if (!hasAccept) {
        request.headers.set(
          HttpHeaders.acceptHeader,
          'image/avif,image/webp,image/apng,image/*,*/*;q=0.8',
        );
      }
      final response = await request.close();
      if (response.statusCode < 200 || response.statusCode >= 300) {
        await response.drain<void>();
        return null;
      }
      final tmp = File(
        '${file.path}.${DateTime.now().microsecondsSinceEpoch}.part',
      );
      try {
        final sink = tmp.openWrite();
        final totalBytes = response.contentLength;
        final progressNotifier = _progressByUrl.putIfAbsent(
          key,
          () => ValueNotifier<double?>(null),
        );
        var receivedBytes = 0;
        double? lastReported;
        try {
          await for (final chunk in response) {
            sink.add(chunk);
            receivedBytes += chunk.length;
            if (totalBytes > 0) {
              final ratio = (receivedBytes / totalBytes).clamp(0.0, 1.0);
              if (lastReported == null ||
                  (ratio - lastReported).abs() >= 0.01 ||
                  ratio >= 1.0) {
                lastReported = ratio;
                progressNotifier.value = ratio;
              }
            }
          }
          await sink.flush();
        } finally {
          await sink.close();
        }
        if (await tmp.length() == 0) {
          await tmp.delete();
          return null;
        }
        await tmp.rename(file.path);
        progressNotifier.value = 1.0;
        return file.path;
      } finally {
        if (await tmp.exists()) await tmp.delete();
      }
    });
  }

  static String _extensionOf(String url) {
    final path = Uri.tryParse(url)?.path.toLowerCase() ?? '';
    for (final ext in const [
      '.jpg',
      '.jpeg',
      '.png',
      '.gif',
      '.webp',
      '.avif',
    ]) {
      if (path.endsWith(ext)) return ext;
    }
    return '.img';
  }

  void evictUrl(String url) {
    final trimmed = url.trim();
    _paths.evict(trimmed);
    _failedAtByUrl.remove(trimmed);
  }

  void clearPaths() {
    _paths.clear();
    clearFailures();
  }

  void clearFailures() {
    _failedAtByUrl.clear();
  }

  @visibleForTesting
  void resetForTest({Directory Function()? directory}) {
    _externalDirectory = directory ?? () => Directory(externalDirectory);
    _paths.clear();
    _progressByUrl.clear();
    _failedAtByUrl.clear();
    _pendingWaiterByUrl.clear();
    _activeLoads = 0;
    for (final q in [_focusedWaiters, _highWaiters, _normalWaiters]) {
      while (q.isNotEmpty) {
        final waiter = q.removeFirst();
        if (!waiter.completer.isCompleted) waiter.completer.complete();
      }
    }
    _sharedHttpClient?.close(force: true);
    _sharedHttpClient = null;
  }

  Directory Function() _externalDirectory = () => Directory(externalDirectory);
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
    final host = Uri.tryParse(normalizeRemoteUrl(url))?.host.toLowerCase() ?? '';
    return host == 'pximg.net' || host.endsWith('.pximg.net');
  }

  static bool isPawchiveUrl(String url) {
    final host = Uri.tryParse(normalizeRemoteUrl(url))?.host.toLowerCase() ?? '';
    return host == 'pawchive.pw' || host.endsWith('.pawchive.pw');
  }

  static bool isAibooruUrl(String url) {
    final host = Uri.tryParse(normalizeRemoteUrl(url))?.host.toLowerCase() ?? '';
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

  @override
  void initState() {
    super.initState();
    _kickoffLoad(fromBuildLifecycle: true);
    _resolveThumbnailPreview();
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
      _detachSizeObserver();
      _kickoffLoad(fromBuildLifecycle: true);
      _resolveThumbnailPreview();
    } else if (_loading && widget.priority != oldWidget.priority) {
      PtiloImageCacheCoordinator.instance.promoteUrl(
        _cacheKey,
        _effectivePriority,
      );
    }
  }

  @override
  void dispose() {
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
        ? cache.resolveToLocalPath(client, url)
        : cache.resolveWithHeaders(
            url,
            PtiloAsyncImage.effectiveNetworkHeadersFor(
              url,
              headers: widget.headers,
            ),
          );
    load.then((path) {
      if (!mounted ||
          gen != _loadGeneration ||
          path == null ||
          _localPath != null)
        return;
      setState(() => _thumbnailLocalPath = path);
    });
  }

  Future<void> _kickoffLoad({bool fromBuildLifecycle = false}) async {
    final useKotlin = _shouldUseKotlinCache;
    if (!useKotlin && !_shouldUseDiskCache) return;
    final url = _normalizedUrl;

    final cached = PtiloImageCacheCoordinator.instance.peekCachedPath(
      _cacheKey,
    );
    if (cached != null) {
      final generation = _loadGeneration;
      final key = _cacheKey;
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

    final path = useKotlin
        ? await PtiloImageCacheCoordinator.instance.resolveToLocalPath(
            widget.client!,
            url,
            priority: _effectivePriority,
          )
        : await PtiloImageCacheCoordinator.instance.resolveWithHeaders(
            url,
            _effectiveNetworkHeaders,
            priority: _effectivePriority,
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
    final thumbProvider = FileImage(File(thumbPath));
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
    if (!_hasRemoteUrl ||
        (localPath == null &&
            (_shouldUseKotlinCache || _shouldUseDiskCache) &&
            !_kotlinCacheFailed)) {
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
