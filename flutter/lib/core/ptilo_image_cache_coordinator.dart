part of 'ptilo_async_image.dart';

/// Share in-flight image reads across views. Only successful paths
/// enter the LRU. The progress object identifies the current writer.
final class PtiloImageCacheCoordinator {
  PtiloImageCacheCoordinator._();

  static final PtiloImageCacheCoordinator instance =
      PtiloImageCacheCoordinator._();

  static const Duration _failureCooldown = Duration(seconds: 60);
  static const Duration _thumbnailConnectTimeout = Duration(seconds: 6);
  static const Duration _thumbnailIdleLimit = Duration(seconds: 10);
  static const Duration _fullConnectTimeout = Duration(seconds: 15);
  static const Duration _fullIdleLimit = Duration(seconds: 30);
  static const _maxMetadataEntries = 4096;

  final _requests = VenireRequestGroup<String, String?>();
  final _thumbnailRequests = VenireRequestGroup<String, String?>(
    scheduler: VenireRequestScheduler(
      maxConcurrent: 16,
      reserved: 2,
      secondaryDuringFocus: 4,
    ),
  );
  final _paths = PtiloLruMap<String, String>(maxEntries: _maxMetadataEntries);
  final _verifiedAtByKey = <String, DateTime>{};
  static const Duration _pathVerifyTtl = Duration(seconds: 5);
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
  final _failedAtByUrl = <String, DateTime>{};

  /// 返回指定 URL 当前下载进度的只读监听源（0.0..1.0，未知总字节数时为 null）。
  ValueListenable<double?> progressListenableFor(String url) {
    final trimmed = url.trim();
    return _progressByUrl.putIfAbsent(
      trimmed,
      () => ValueNotifier<double?>(null),
    );
  }

  HttpClient? _sharedHttpClient;
  HttpClient? _thumbnailHttpClientInstance;

  HttpClient _httpClient({bool isThumbnail = false}) {
    if (isThumbnail) {
      return _thumbnailHttpClientInstance ??= (HttpClient()
        ..connectionTimeout = _thumbnailConnectTimeout
        ..idleTimeout = _thumbnailIdleLimit
        ..maxConnectionsPerHost = VenireRequestScheduler.shared.maxConcurrent);
    }
    return _sharedHttpClient ??= (HttpClient()
      ..connectionTimeout = _fullConnectTimeout
      ..idleTimeout = _fullIdleLimit
      ..maxConnectionsPerHost = VenireRequestScheduler.shared.maxConcurrent);
  }

  void _remember<T>(Map<String, T> cache, String url, T value) {
    cache.remove(url);
    cache[url] = value;
    if (cache.length > _maxMetadataEntries) cache.remove(cache.keys.first);
  }

  String? peekCachedPath(String key) => _paths[key.trim()];

  bool isRecentlyVerified(String key) {
    final verifiedAt = _verifiedAtByKey[key.trim()];
    if (verifiedAt == null) return false;
    return DateTime.now().difference(verifiedAt) < _pathVerifyTtl;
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

  Future<String?> existingPath(String key) async {
    final trimmed = key.trim();
    final path = peekCachedPath(trimmed);
    if (path != null) {
      if (await File(path).exists()) {
        _remember(_verifiedAtByKey, trimmed, DateTime.now());
        return path;
      }
      if (peekCachedPath(trimmed) == path) {
        _paths.remove(trimmed);
        _verifiedAtByKey.remove(trimmed);
      }
    }
    return null;
  }

  String? _peekExternalPathForKeySync(String key) {
    // 滚动热路径仅做内存 LRU 同步命中，磁盘探测全部留在异步 existingExternalPath 中。
    return peekCachedPath(key);
  }

  /// 同步探测外站图片是否命中内存缓存（不执行同步磁盘 IO，避免阻塞滚动帧）；
  /// 当列表卡片与详情/阅读器 `headers` 不一致时（如收藏页空 headers vs 详情页带 Referer），
  /// 可按 [fallbackEmptyHeaders] 顺带匹配空 headers 的缓存键。
  String? peekExternalPathSync(
    String url,
    Map<String, String> headers, {
    bool fallbackEmptyHeaders = true,
  }) {
    final trimmed = url.trim();
    if (trimmed.isEmpty) return null;
    final key = externalKey(trimmed, headers);
    final direct = _peekExternalPathForKeySync(key);
    if (direct != null) return direct;
    if (fallbackEmptyHeaders && headers.isNotEmpty) {
      return _peekExternalPathForKeySync(externalKey(trimmed, const {}));
    }
    return null;
  }

  Future<String?> _existingExternalPathForKey(
    String trimmedUrl,
    String key,
  ) async {
    final mem = await existingPath(key);
    if (mem != null) return mem;
    final dir = _externalDirectory();
    final diskFile = File(
      '${dir.path}${Platform.pathSeparator}$key${_extensionOf(trimmedUrl)}',
    );
    if (await diskFile.exists() && await diskFile.length() > 0) {
      _paths[key] = diskFile.path;
      return diskFile.path;
    }
    return null;
  }

  /// 异步检查外站图片是否已落盘（不触发任何网络请求），支持空 headers 键回退。
  Future<String?> existingExternalPath(
    String url,
    Map<String, String> headers, {
    bool fallbackEmptyHeaders = true,
  }) async {
    final trimmed = url.trim();
    if (trimmed.isEmpty) return null;
    final key = externalKey(trimmed, headers);
    final direct = await _existingExternalPathForKey(trimmed, key);
    if (direct != null) return direct;
    if (fallbackEmptyHeaders && headers.isNotEmpty) {
      return _existingExternalPathForKey(
        trimmed,
        externalKey(trimmed, const {}),
      );
    }
    return null;
  }

  VenireRequestGroup<String, String?> _groupFor({required bool isThumbnail}) =>
      isThumbnail ? _thumbnailRequests : _requests;

  Future<String?> _resolve(
    String key,
    PtiloImageLoadPriority priority,
    VenireRequestScope? scope,
    Future<String?> Function(ValueNotifier<double?> progress) load, {
    bool isThumbnail = false,
  }) async {
    if (scope?.isDisposed == true || hasRecentFailure(key)) return null;
    final group = _groupFor(isThumbnail: isThumbnail);
    final progress = _progressByUrl.putIfAbsent(
      key,
      () => ValueNotifier<double?>(null),
    );
    bool current() => identical(_progressByUrl[key], progress);
    try {
      if (peekCachedPath(key) != null) {
        final path = await existingPath(key);
        if (path != null || !current()) return path;
      }
      return await group.run(
        key,
        () async {
          // A cache clear may have detached this job while it was queued.
          if (!current()) return null;
          String? result;
          try {
            result = await load(progress);
          } catch (_) {
            // Preserve fallback for transport and disk failures.
          }
          if (current()) {
            if (result != null) {
              _paths[key] = result;
              _remember(_verifiedAtByKey, key, DateTime.now());
              _failedAtByUrl.remove(key);
            } else {
              _remember(_failedAtByUrl, key, DateTime.now());
            }
          }
          return result;
        },
        priority: priority,
        scope: scope,
      );
    } on VenireRequestCancelled {
      return null;
    } finally {
      // A new view can reattach synchronously before cancellation unwinds.
      if (current() &&
          !_requests.isPending(key) &&
          !_thumbnailRequests.isPending(key)) {
        _progressByUrl.remove(key);
      }
    }
  }

  Future<String?> resolveToLocalPath(
    PtiloCoreClient client,
    String url, {
    PtiloImageLoadPriority priority = PtiloImageLoadPriority.normal,
    VenireRequestScope? scope,
  }) {
    final trimmed = url.trim();
    if (trimmed.isEmpty) return Future.value(null);
    return _resolve(trimmed, priority, scope, (_) async {
      final cached = await client.fetchImageToCache(trimmed);
      return cached.path.isNotEmpty && await File(cached.path).exists()
          ? cached.path
          : null;
    });
  }

  static String _inferSourceId(String url, String? explicit) {
    final trimmed = explicit?.trim();
    if (trimmed != null && trimmed.isNotEmpty) return trimmed;
    final host = Uri.tryParse(url)?.host.toLowerCase() ?? '';
    if (host.contains('donmai.us')) return 'danbooru';
    if (host.contains('yande.re')) return 'yandere';
    if (host.contains('konachan')) return 'konachan';
    if (host.contains('gelbooru')) return 'gelbooru';
    if (host.contains('safebooru')) return 'safebooru';
    return 'external';
  }

  Future<String?> resolveWithHeaders(
    String url,
    Map<String, String> headers, {
    PtiloImageLoadPriority priority = PtiloImageLoadPriority.normal,
    VenireRequestScope? scope,
    PtiloCoreClient? client,
    String? sourceId,
    bool isThumbnail = false,
  }) {
    final trimmed = url.trim();
    if (trimmed.isEmpty) return Future.value(null);
    final key = externalKey(trimmed, headers);
    return _resolve(
      key,
      priority,
      scope,
      (progressNotifier) async {
        final dir = _externalDirectory();
        await dir.create(recursive: true);
        final file = File(
          '${dir.path}${Platform.pathSeparator}$key${_extensionOf(trimmed)}',
        );
        if (await file.exists() && await file.length() > 0) {
          return file.path;
        }
        // 优先走 Rust reqwest HTTP/2 多路复用连接池（统一代理策略、连接复用与 Referer）
        if (client != null && client.isLiveKotlinDaemon) {
          try {
            final resp = await client.transport.invoke(
              'media.fetch_external_image',
              {
                'url': trimmed,
                'sourceId': _inferSourceId(trimmed, sourceId),
                'cacheDir': dir.path,
                'cacheKey': key,
                'isThumbnail': isThumbnail,
                'headers': headers,
              },
            );
            final res = resp.result;
            final data = res is Map && res['data'] is Map
                ? res['data'] as Map
                : res;
            final rustPath = data is Map
                ? (data['path'] as String?)?.trim()
                : null;
            if (rustPath != null && rustPath.isNotEmpty) {
              final rustFile = File(rustPath);
              if (await rustFile.exists() && await rustFile.length() > 0) {
                progressNotifier.value = 1.0;
                return rustFile.path;
              }
            }
          } catch (_) {
            // Rust 通道不可用或失败时回退至 Dart HttpClient 直连
          }
        }
        final httpClient = _httpClient(isThumbnail: isThumbnail);
        final request = await httpClient.getUrl(Uri.parse(trimmed));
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
        final idleLimit = isThumbnail ? _thumbnailIdleLimit : _fullIdleLimit;
        final response = await request.close().timeout(
          idleLimit,
          onTimeout: () {
            request.abort();
            throw TimeoutException('Image response timed out');
          },
        );
        if (response.statusCode < 200 || response.statusCode >= 300) {
          await response.timeout(idleLimit).drain<void>();
          return null;
        }
        final tmp = File(
          '${file.path}.${DateTime.now().microsecondsSinceEpoch}.part',
        );
        try {
          final sink = tmp.openWrite();
          final totalBytes = response.contentLength;
          var receivedBytes = 0;
          double? lastReported;
          try {
            await for (final chunk in response.timeout(idleLimit)) {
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
          if (!identical(_progressByUrl[key], progressNotifier)) return null;
          await tmp.rename(file.path);
          progressNotifier.value = 1.0;
          return file.path;
        } finally {
          if (await tmp.exists()) await tmp.delete();
        }
      },
      isThumbnail: isThumbnail,
    );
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
    _requests.forget(trimmed);
    _thumbnailRequests.forget(trimmed);
    _progressByUrl.remove(trimmed);
    _paths.remove(trimmed);
    _verifiedAtByKey.remove(trimmed);
    _failedAtByUrl.remove(trimmed);
  }

  void clearPaths() {
    _requests.clear();
    _thumbnailRequests.clear();
    _paths.clear();
    _verifiedAtByKey.clear();
    _progressByUrl.clear();
    clearFailures();
  }

  void clearFailures() {
    _failedAtByUrl.clear();
  }

  @visibleForTesting
  void resetForTest({Directory Function()? directory}) {
    _externalDirectory = directory ?? () => Directory(externalDirectory);
    _requests.clear();
    _thumbnailRequests.clear();
    _paths.clear();
    _verifiedAtByKey.clear();
    _progressByUrl.clear();
    _failedAtByUrl.clear();
    _sharedHttpClient?.close(force: true);
    _sharedHttpClient = null;
    _thumbnailHttpClientInstance?.close(force: true);
    _thumbnailHttpClientInstance = null;
  }

  Directory Function() _externalDirectory = () => Directory(externalDirectory);
}
