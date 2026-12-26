part of 'ptilo_workspace_controller.dart';

/// 作品、画师与标签的一键系统浏览器原站跳转。
extension PtiloWorkspaceBrowserActions on PtiloWorkspaceController {
  static const _pixivHost = 'www.pixiv.net';

  /// 在系统默认浏览器或指定程序中打开外部链接。
  Future<bool> openExternalUrl(String url, {String? programPath}) async {
    final outcome = await PtiloDownloadOpener.openExternalUrl(
      url,
      programPath: programPath,
    );
    if (!outcome.ok && outcome.reason != null && outcome.reason!.isNotEmpty) {
      VenireNotifyGateway.instance.submit(
        VenireNotifyEvent(
          topic: const VenireNotifyTopic(
            id: 'ptilo.browser',
            policy: VenireNotifyPolicy.actionFeedback,
            throttle: Duration.zero,
          ),
          tone: VenireTone.error,
          title: '无法打开浏览器',
          message: outcome.reason!,
          userInitiated: true,
        ),
      );
    }
    return outcome.ok;
  }

  /// 在浏览器中打开作品原站页面（Pixiv 走 artworks/{id} / novel/show.php，外站走 Rust `build_canonical_web_links`）。
  Future<bool> openArtworkInBrowser(
    PtiloArtworkItem art, {
    String? programPath,
  }) async {
    if (sourceCapabilities.isPixivBacked(art.sourceId) && art.numericId > 0) {
      final uri = art.mediaType == PtiloMediaLens.novel
          ? Uri.https(_pixivHost, '/novel/show.php', {'id': '${art.numericId}'})
          : Uri.https(_pixivHost, '/artworks/${art.numericId}');
      return openExternalUrl(uri.toString(), programPath: programPath);
    }
    final links = await _safeCall(() => fetchCanonicalWebLinksForArtwork(art));
    final postUrl = (links?['postUrl'] as String?)?.trim() ?? '';
    final sourceUrl = externalExtrasCache[art.detailCacheKey]?.sourceUrl?.trim() ?? '';
    final homeUrl = (links?['homeUrl'] as String?)?.trim() ?? '';
    final target = postUrl.isNotEmpty
        ? postUrl
        : (sourceUrl.isNotEmpty ? sourceUrl : homeUrl);
    if (target.isEmpty) return false;
    return openExternalUrl(target, programPath: programPath);
  }

  /// 在浏览器中打开画师原站主页（Pixiv 走 users/{id}，外站走 Rust `build_canonical_web_links`）。
  Future<bool> openArtistInBrowser(String artistId) async {
    final trimmed = artistId.trim();
    if (trimmed.isEmpty) return false;
    if (trimmed.startsWith('booru:')) {
      final stripped = trimmed.substring('booru:'.length);
      final parts = stripped.split(':');
      final sourceId = parts.isNotEmpty && parts.first.trim().isNotEmpty
          ? parts.first.trim()
          : '';
      if (sourceId.isEmpty) return false;
      final service = parts.length >= 3 ? parts[1].trim() : null;
      final rawArtist = parts.length >= 3
          ? parts.sublist(2).join(':').trim()
          : (parts.length == 2 ? parts[1].trim() : '');
      final engine =
          PtiloExternalSourcesMixin.resolveRustEngineForSource(sourceId) ??
          sourceId;
      final creds = sourceRegistry.credentialsFor(sourceId);
      final source = sourceRegistry.byId(sourceId);
      final baseUrl = creds.customBaseUrl.trim().isNotEmpty
          ? creds.customBaseUrl.trim()
          : source?.descriptor.baseUrl;
      final links = await _safeCall(
        () => client.fetchCanonicalWebLinksRust(
          engine: engine,
          sourceId: sourceId,
          baseUrl: baseUrl,
          artist: rawArtist,
          creatorService: service,
        ),
      );
      final artistUrl = (links?['artistUrl'] as String?)?.trim() ?? '';
      final homeUrl = (links?['homeUrl'] as String?)?.trim() ?? '';
      final target = artistUrl.isNotEmpty ? artistUrl : homeUrl;
      if (target.isEmpty) return false;
      return openExternalUrl(target);
    }
    final raw = trimmed.startsWith('artist:')
        ? trimmed.substring('artist:'.length)
        : trimmed;
    final uid = int.tryParse(raw);
    if (uid != null && uid > 0) {
      return openExternalUrl(Uri.https(_pixivHost, '/users/$uid').toString());
    }
    return false;
  }

  /// 在浏览器中打开标签原站搜索页（Pixiv 或当前外站）。
  Future<bool> openTagInBrowser(String tag, {String? sourceId}) async {
    final cleanTag = tag.trim();
    if (cleanTag.isEmpty) return false;
    final sid = (sourceId ?? activeSearchSourceId).trim();
    if (sid.isEmpty || sid == 'pixiv' || sid == 'all_prisma') {
      return openExternalUrl(
        Uri.https(_pixivHost, '/tags/$cleanTag/artworks').toString(),
      );
    }
    final engine = PtiloExternalSourcesMixin.resolveRustEngineForSource(sid);
    if (engine == null) return false;
    final creds = sourceRegistry.credentialsFor(sid);
    final source = sourceRegistry.byId(sid);
    final baseUrl = creds.customBaseUrl.trim().isNotEmpty
        ? creds.customBaseUrl.trim()
        : source?.descriptor.baseUrl;
    final links = await _safeCall(
      () => client.fetchCanonicalWebLinksRust(
        engine: engine,
        sourceId: sid,
        baseUrl: baseUrl,
        tag: cleanTag,
      ),
    );
    final tagUrl = (links?['tagUrl'] as String?)?.trim() ?? '';
    final homeUrl = (links?['homeUrl'] as String?)?.trim() ?? '';
    final target = tagUrl.isNotEmpty ? tagUrl : homeUrl;
    if (target.isEmpty) return false;
    return openExternalUrl(target);
  }
}
