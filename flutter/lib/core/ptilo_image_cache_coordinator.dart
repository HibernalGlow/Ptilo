part of 'ptilo_async_image.dart';

/// Share in-flight image reads across views. Only successful paths
/// enter the LRU. The progress object identifies the current writer.
final class PtiloImageCacheCoordinator {
  PtiloImageCacheCoordinator._();

  static final PtiloImageCacheCoordinator instance =
      PtiloImageCacheCoordinator._();

  static const Duration _failureCooldown = Duration(seconds: 60);
  static const _maxMetadataEntries = 4096;
  final _requests = VenireRequestGroup<String, String?>();
  final _paths = PtiloLruMap<String, String>(maxEntries: _maxMetadataEntries);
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

  HttpClient _httpClient() => _sharedHttpClient ??= (HttpClient()
    ..connectionTimeout = const Duration(seconds: 15)
    ..idleTimeout = const Duration(seconds: 15)
    ..maxConnectionsPerHost = VenireRequestScheduler.shared.maxConcurrent);

  void _remember<T>(Map<String, T> cache, String url, T value) {
    cache.remove(url);
    cache[url] = value;
    if (cache.length > _maxMetadataEntries) cache.remove(cache.keys.first);
  }

  String? peekCachedPath(String key) => _paths[key.trim()];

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
      if (peekCachedPath(key) == path) _paths.remove(key);
    }
    return null;
  }

  Future<String?> _resolve(
    String key,
    PtiloImageLoadPriority priority,
    VenireRequestScope? scope,
    Future<String?> Function(ValueNotifier<double?> progress) load,
  ) async {
    if (scope?.isDisposed == true || hasRecentFailure(key)) return null;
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
      return await _requests.run(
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
      if (current() && !_requests.isPending(key)) _progressByUrl.remove(key);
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

  Future<String?> resolveWithHeaders(
    String url,
    Map<String, String> headers, {
    PtiloImageLoadPriority priority = PtiloImageLoadPriority.normal,
    VenireRequestScope? scope,
  }) {
    final trimmed = url.trim();
    if (trimmed.isEmpty) return Future.value(null);
    final key = externalKey(trimmed, headers);
    return _resolve(key, priority, scope, (progressNotifier) async {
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
      const idleLimit = Duration(seconds: 30);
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
    _requests.forget(trimmed);
    _progressByUrl.remove(trimmed);
    _paths.remove(trimmed);
    _failedAtByUrl.remove(trimmed);
  }

  void clearPaths() {
    _requests.clear();
    _paths.clear();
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
    _paths.clear();
    _progressByUrl.clear();
    _failedAtByUrl.clear();
    _sharedHttpClient?.close(force: true);
    _sharedHttpClient = null;
  }

  Directory Function() _externalDirectory = () => Directory(externalDirectory);
}
