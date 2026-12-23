import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

enum PtiloMangaReadMode {
  paged('分页阅读'),
  adaptiveStrip('长条自适应');

  const PtiloMangaReadMode(this.label);
  final String label;
}

/// 单点默认阅读模式解析（GAP-READ-001）：统一设置舞台、Bento 磁贴与漫画阅读器的默认值。
const String kPtiloDefaultReaderMode = 'paged';

String resolvePtiloDefaultReaderMode(PtiloSettingsStore store) {
  final raw = store.stringValue('reader.mode', '').trim().toLowerCase();
  if (raw == 'adaptive' || raw == 'paged' || raw == 'v3_shaft') {
    return raw;
  }
  return kPtiloDefaultReaderMode;
}

/// 1:1 复刻原版 `PtiloMangaReader.kt`：
/// - 支持分页（PageView + 左右/右开 RTL 翻页）与长条自适应滚动模式切换；
/// - 内置 `InteractiveViewer` 缩放、底部页码进度滑块、顶/底 HUD 点击显隐、与 Rossi 无损阅读器一键移交。
class PtiloMangaReaderView extends StatefulWidget {
  const PtiloMangaReaderView({
    super.key,
    required this.title,
    required this.pageUrls,
    required this.client,
    required this.settingsStore,
    this.workKey,
    this.accountId = 0,
    this.initialPage = 0,
    this.headers,
    this.onClose,
    this.onHandoffToRossi,
  });

  final String title;
  final List<String> pageUrls;
  final PtiloCoreClient client;
  final PtiloSettingsStore settingsStore;
  final String? workKey;
  final int accountId;
  final int initialPage;
  final Map<String, String>? headers;
  final VoidCallback? onClose;
  final ValueChanged<int>? onHandoffToRossi;

  @override
  State<PtiloMangaReaderView> createState() => _PtiloMangaReaderViewState();
}

class _PtiloMangaReaderViewState extends State<PtiloMangaReaderView> {
  late PageController _pageController;
  late int _currentPage;
  late PtiloMangaReadMode _mode;
  late bool _rightToLeft;
  bool _showHud = true;

  String get _resolvedWorkKey {
    final explicit = widget.workKey?.trim();
    if (explicit != null && explicit.isNotEmpty) return explicit;
    return 'manga:${widget.title.hashCode}';
  }

  @override
  void initState() {
    super.initState();
    final safeInitial = widget.pageUrls.isEmpty
        ? 0
        : widget.initialPage.clamp(0, widget.pageUrls.length - 1);
    _currentPage = safeInitial;
    _pageController = PageController(initialPage: safeInitial);
    _mode = resolvePtiloDefaultReaderMode(widget.settingsStore) == 'adaptive'
        ? PtiloMangaReadMode.adaptiveStrip
        : PtiloMangaReadMode.paged;
    _rightToLeft = widget.settingsStore.boolValue('reader.rightToLeft', false);
    unawaited(_restoreSavedPage());
  }

  Future<void> _restoreSavedPage() async {
    if (widget.initialPage > 0 || widget.pageUrls.isEmpty) return;
    try {
      final progress = await widget.client.getReaderProgress(
        accountId: widget.accountId,
        workKey: _resolvedWorkKey,
      );
      if (!mounted || progress == null || _currentPage != 0) return;
      final saved = (progress['position'] as num?)?.toInt() ?? 0;
      if (saved <= 0) return;
      final target = saved.clamp(0, widget.pageUrls.length - 1);
      setState(() => _currentPage = target);
      if (_mode == PtiloMangaReadMode.paged && _pageController.hasClients) {
        _pageController.jumpToPage(target);
      }
    } catch (_) {}
  }

  void _persistPage([int? page]) {
    if (widget.pageUrls.isEmpty) return;
    final target = (page ?? _currentPage).clamp(0, widget.pageUrls.length - 1);
    unawaited(
      widget.client
          .saveReaderProgress(
            accountId: widget.accountId,
            workKey: _resolvedWorkKey,
            workType: 'manga',
            position: target,
            total: widget.pageUrls.length,
            scrollRatio: (target + 1) / widget.pageUrls.length,
          )
          .catchError((_) => false),
    );
  }

  @override
  void dispose() {
    _persistPage();
    _pageController.dispose();
    super.dispose();
  }

  void _jumpToPage(int page) {
    if (widget.pageUrls.isEmpty) return;
    final clamped = page.clamp(0, widget.pageUrls.length - 1);
    setState(() => _currentPage = clamped);
    if (_mode == PtiloMangaReadMode.paged && _pageController.hasClients) {
      _pageController.jumpToPage(clamped);
    }
    _persistPage(clamped);
  }

  @override
  Widget build(BuildContext context) {
    final shell = VenireShellScope.maybeOf(context);
    final hasEmbeddedRossi =
        shell != null &&
        shell.registeredModules.any(
          (m) => m is VenireEmbeddedImageReaderProvider,
        ) &&
        widget.pageUrls.isNotEmpty;
    if (hasEmbeddedRossi) {
      return VenireImageReaderHost(
        request: OpenMediaRequest(
          sourceId: 'pixiv',
          uri: 'ptilo://manga/${widget.title.hashCode}',
          title: widget.title,
          initialPage: _currentPage,
          pageUrls: widget.pageUrls,
          headers: widget.headers ?? const {},
          sessionDelegate: const ReaderSessionDelegate(
            persistInHostHistory: false,
          ),
        ),
        fallback: _buildFallbackReader,
      );
    }
    return _buildFallbackReader(context);
  }

  Widget _buildFallbackReader(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final total = widget.pageUrls.length;

    return Scaffold(
      key: const ValueKey('ptilo_manga_reader_view'),
      backgroundColor: Colors.black,
      body: Stack(
        children: [
          GestureDetector(
            onTap: () => setState(() => _showHud = !_showHud),
            child: total == 0
                ? Center(
                    child: Text(
                      t.ptilo.no_readable_image_pages_yet,
                      style: TextStyle(color: scheme.onSurfaceVariant),
                    ),
                  )
                : _mode == PtiloMangaReadMode.paged
                ? PageView.builder(
                    key: const ValueKey('ptilo_manga_reader_pager'),
                    controller: _pageController,
                    reverse: _rightToLeft,
                    itemCount: total,
                    onPageChanged: (i) {
                      setState(() => _currentPage = i);
                      _persistPage(i);
                    },
                    itemBuilder: (context, idx) => InteractiveViewer(
                      minScale: 1.0,
                      maxScale: 4.0,
                      child: Center(
                        child: PtiloAsyncImage(
                          url: widget.pageUrls[idx],
                          client: widget.client,
                          fit: BoxFit.contain,
                          headers: widget.headers ?? const {},
                        ),
                      ),
                    ),
                  )
                : ListView.builder(
                    key: const ValueKey('ptilo_manga_reader_strip'),
                    itemCount: total,
                    itemBuilder: (context, idx) => PtiloAsyncImage(
                      url: widget.pageUrls[idx],
                      client: widget.client,
                      fit: BoxFit.fitWidth,
                      headers: widget.headers ?? const {},
                    ),
                  ),
          ),
          if (_showHud) ...[
            Positioned(
              top: 0,
              left: 0,
              right: 0,
              child: SafeArea(
                bottom: false,
                child: Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 12,
                    vertical: 8,
                  ),
                  color: Colors.black.withValues(alpha: 0.65),
                  child: Row(
                    children: [
                      if (widget.onClose != null)
                        IconButton(
                          key: const ValueKey('manga_reader_close'),
                          onPressed: widget.onClose,
                          icon: const GlyphIcon(AppGlyphs.arrowBack, color: Colors.white),
                        ),
                      Expanded(
                        child: Text(
                          widget.title,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: const TextStyle(
                            color: Colors.white,
                            fontWeight: FontWeight.w700,
                            fontSize: 15,
                          ),
                        ),
                      ),
                      IconButton(
                        key: const ValueKey('manga_reader_translate'),
                        tooltip: '翻译当前页',
                        onPressed: () {
                          if (widget.onHandoffToRossi != null) {
                            widget.onHandoffToRossi!(_currentPage);
                            return;
                          }
                          ScaffoldMessenger.of(context).showSnackBar(
                            const SnackBar(
                              content: Text(
                                '当前为回退阅读器，请切换至 Rossi 阅读器使用图片翻译',
                              ),
                            ),
                          );
                        },
                        icon: const GlyphIcon(
                          AppGlyphs.translate,
                          color: Colors.white,
                          size: 20,
                        ),
                      ),
                      const SizedBox(width: 4),
                      ActionChip(
                        key: const ValueKey('manga_reader_mode_toggle'),
                        label: Text(_mode.label),
                        onPressed: () {
                          final next = _mode == PtiloMangaReadMode.paged
                              ? PtiloMangaReadMode.adaptiveStrip
                              : PtiloMangaReadMode.paged;
                          setState(() => _mode = next);
                          widget.settingsStore.setValue(
                            'reader.mode',
                            next == PtiloMangaReadMode.adaptiveStrip
                                ? 'adaptive'
                                : 'paged',
                          );
                        },
                      ),
                      const SizedBox(width: 6),
                      ActionChip(
                        key: const ValueKey('manga_reader_rtl_toggle'),
                        label: Text(_rightToLeft ? t.ptilo.right_open_rtl : t.ptilo.left_open_ltr),
                        onPressed: () {
                          setState(() => _rightToLeft = !_rightToLeft);
                          widget.settingsStore.setValue(
                            'reader.rightToLeft',
                            _rightToLeft,
                          );
                        },
                      ),
                      if (widget.onHandoffToRossi != null) ...[
                        const SizedBox(width: 4),
                        VenireMoreMenuButton(
                          key: const ValueKey('manga_reader_more_menu'),
                          tooltip: '更多',
                          child: const Padding(
                            padding: EdgeInsets.all(8),
                            child: GlyphIcon(AppGlyphs.more, color: Colors.white, size: 20),
                          ),
                          itemsBuilder: (context) => [
                            VenireMoreMenuItem(
                              icon: Icons.menu_book_rounded,
                              label: t.ptilo.rossi_viewer,
                              onPressed: () =>
                                  widget.onHandoffToRossi!(_currentPage),
                            ),
                          ],
                        ),
                      ],
                    ],
                  ),
                ),
              ),
            ),
            if (total > 1)
              Positioned(
                bottom: 0,
                left: 0,
                right: 0,
                child: SafeArea(
                  top: false,
                  child: Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 16,
                      vertical: 10,
                    ),
                    color: Colors.black.withValues(alpha: 0.7),
                    child: Row(
                      children: [
                        Text(
                          '${_currentPage + 1} / $total',
                          key: const ValueKey('manga_reader_page_counter'),
                          style: const TextStyle(
                            color: Colors.white,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        Expanded(
                          child: VenireSlider(
                            value: _currentPage.toDouble(),
                            min: 0,
                            max: (total - 1).toDouble(),
                            divisions: total - 1,
                            onChanged: (v) => _jumpToPage(v.round()),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
          ],
        ],
      ),
    );
  }
}
