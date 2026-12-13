import 'dart:math' as math;

import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// Rust `booru.post_notes` 返回的单条翻译注释（按原图像素坐标定位）。
class PtiloExternalPostNote {
  const PtiloExternalPostNote({
    required this.id,
    required this.x,
    required this.y,
    required this.width,
    required this.height,
    required this.body,
    required this.plainBody,
  });

  final String id;
  final int x;
  final int y;
  final int width;
  final int height;
  final String body;
  final String plainBody;

  factory PtiloExternalPostNote.fromJson(Map<String, Object?> json) {
    return PtiloExternalPostNote(
      id: '${json['id'] ?? ''}',
      x: (json['x'] as num?)?.toInt() ?? 0,
      y: (json['y'] as num?)?.toInt() ?? 0,
      width: (json['width'] as num?)?.toInt() ?? 0,
      height: (json['height'] as num?)?.toInt() ?? 0,
      body: (json['body'] as String?) ?? '',
      plainBody:
          (json['plainBody'] as String?) ?? (json['body'] as String?) ?? '',
    );
  }
}

/// Rust `booru.extract_cloud_links` 返回的云盘外链与提取码。
class PtiloCloudLinkItem {
  const PtiloCloudLinkItem({
    required this.url,
    required this.service,
    required this.title,
    this.directStreamUrl,
    this.isFolder = false,
    this.isStreamable = false,
    this.detectedCode,
  });

  final String url;
  final String service;
  final String title;
  final String? directStreamUrl;
  final bool isFolder;
  final bool isStreamable;
  final String? detectedCode;

  factory PtiloCloudLinkItem.fromJson(Map<String, Object?> json) {
    return PtiloCloudLinkItem(
      url: (json['url'] as String?) ?? '',
      service: (json['service'] as String?) ?? 'external',
      title: (json['title'] as String?) ?? '',
      directStreamUrl: json['directStreamUrl'] as String?,
      isFolder: (json['isFolder'] as bool?) ?? false,
      isStreamable: (json['isStreamable'] as bool?) ?? false,
      detectedCode: json['detectedCode'] as String?,
    );
  }
}

/// Rust `booru.artist_commentary` 返回的画师说明（原文 / 译文 + DText Markdown）。
class PtiloArtistCommentary {
  const PtiloArtistCommentary({
    required this.postId,
    required this.originalTitle,
    required this.originalDescription,
    required this.translatedTitle,
    required this.translatedDescription,
    required this.originalMarkdown,
    required this.translatedMarkdown,
  });

  final String postId;
  final String originalTitle;
  final String originalDescription;
  final String translatedTitle;
  final String translatedDescription;
  final String originalMarkdown;
  final String translatedMarkdown;

  bool get hasOriginal =>
      originalTitle.trim().isNotEmpty || originalDescription.trim().isNotEmpty;
  bool get hasTranslation =>
      translatedTitle.trim().isNotEmpty ||
      translatedDescription.trim().isNotEmpty;

  factory PtiloArtistCommentary.fromJson(Map<String, Object?> json) {
    return PtiloArtistCommentary(
      postId: '${json['postId'] ?? ''}',
      originalTitle: (json['originalTitle'] as String?) ?? '',
      originalDescription: (json['originalDescription'] as String?) ?? '',
      translatedTitle: (json['translatedTitle'] as String?) ?? '',
      translatedDescription: (json['translatedDescription'] as String?) ?? '',
      originalMarkdown: (json['originalMarkdown'] as String?) ?? '',
      translatedMarkdown: (json['translatedMarkdown'] as String?) ?? '',
    );
  }
}

/// 外部站点作品详情扩展数据包（聚合 Notes / Cloud Links / Commentary / DText / 标签数量级）。
class PtiloExternalDetailExtras {
  const PtiloExternalDetailExtras({
    this.notes = const [],
    this.cloudLinks = const [],
    this.commentary,
    this.dtextCaptionMarkdown,
    this.cleanedCaption,
    this.sourceUrl,
    this.tagCounts = const {},
  });

  final List<PtiloExternalPostNote> notes;
  final List<PtiloCloudLinkItem> cloudLinks;
  final PtiloArtistCommentary? commentary;
  final String? dtextCaptionMarkdown;
  final String? cleanedCaption;
  final String? sourceUrl;

  /// 标签名（统一小写与空格/下划线归一）-> 对应站点作品数量级。
  final Map<String, int> tagCounts;
}

/// 多源 Fan-Out 单站遥测统计（来自 Rust `booru.fanout_search`）。
class PtiloFanoutSourceStat {
  const PtiloFanoutSourceStat({
    required this.sourceId,
    required this.engine,
    required this.resultCount,
    required this.elapsedMs,
    this.retried = false,
    this.timedOut = false,
    this.error,
  });

  final String sourceId;
  final String engine;
  final int resultCount;
  final int elapsedMs;
  final bool retried;
  final bool timedOut;
  final String? error;

  factory PtiloFanoutSourceStat.fromJson(Map<String, Object?> json) {
    return PtiloFanoutSourceStat(
      sourceId: (json['sourceId'] as String?) ?? '',
      engine: (json['engine'] as String?) ?? '',
      resultCount: (json['resultCount'] as num?)?.toInt() ?? 0,
      elapsedMs: (json['elapsedMs'] as num?)?.toInt() ?? 0,
      retried: (json['retried'] as bool?) ?? false,
      timedOut: (json['timedOut'] as bool?) ?? false,
      error: json['error'] as String?,
    );
  }
}

/// 叠挂在详情页画布上的 Danbooru / Moebooru / e621 翻译注释浮层。
class PtiloNotesOverlayLayer extends StatefulWidget {
  const PtiloNotesOverlayLayer({
    super.key,
    required this.child,
    required this.notes,
    required this.imageWidth,
    required this.imageHeight,
    this.onTapLink,
  });

  final Widget child;
  final List<PtiloExternalPostNote> notes;
  final int imageWidth;
  final int imageHeight;
  final ValueChanged<String>? onTapLink;

  @override
  State<PtiloNotesOverlayLayer> createState() => _PtiloNotesOverlayLayerState();
}

class _PtiloNotesOverlayLayerState extends State<PtiloNotesOverlayLayer> {
  bool _visible = true;
  String? _activeNoteId;

  @override
  void didUpdateWidget(covariant PtiloNotesOverlayLayer oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.notes != widget.notes &&
        !widget.notes.any((n) => n.id == _activeNoteId)) {
      _activeNoteId = null;
    }
  }

  Rect _computeContainRect(Size boxSize) {
    final imgW = widget.imageWidth > 0 ? widget.imageWidth.toDouble() : 1000.0;
    final imgH = widget.imageHeight > 0 ? widget.imageHeight.toDouble() : 1000.0;
    final scale = math.min(boxSize.width / imgW, boxSize.height / imgH);
    final renderW = imgW * scale;
    final renderH = imgH * scale;
    final dx = (boxSize.width - renderW) / 2.0;
    final dy = (boxSize.height - renderH) / 2.0;
    return Rect.fromLTWH(dx, dy, renderW, renderH);
  }

  @override
  Widget build(BuildContext context) {
    if (widget.notes.isEmpty) return widget.child;
    final scheme = Theme.of(context).colorScheme;
    final activeNote = widget.notes
        .cast<PtiloExternalPostNote?>()
        .firstWhere((n) => n?.id == _activeNoteId, orElse: () => null);

    return LayoutBuilder(
      builder: (context, constraints) {
        final rect = _computeContainRect(constraints.biggest);
        final imgW = widget.imageWidth > 0
            ? widget.imageWidth.toDouble()
            : 1000.0;
        final imgH = widget.imageHeight > 0
            ? widget.imageHeight.toDouble()
            : 1000.0;
        final scaleX = rect.width / imgW;
        final scaleY = rect.height / imgH;

        return Stack(
          fit: StackFit.expand,
          children: [
            widget.child,
            if (_visible)
              for (var i = 0; i < widget.notes.length; i++)
                Builder(
                  builder: (context) {
                    final note = widget.notes[i];
                    final left = rect.left + note.x * scaleX;
                    final top = rect.top + note.y * scaleY;
                    final w = math.max(22.0, note.width * scaleX);
                    final h = math.max(18.0, note.height * scaleY);
                    final selected = note.id == _activeNoteId;
                    return Positioned(
                      left: left.clamp(0.0, math.max(0.0, rect.right - 22.0)),
                      top: top.clamp(0.0, math.max(0.0, rect.bottom - 18.0)),
                      width: w.clamp(22.0, math.max(22.0, rect.width)),
                      height: h.clamp(18.0, math.max(18.0, rect.height)),
                      child: GestureDetector(
                        key: ValueKey('ptilo_note_box_${note.id}'),
                        behavior: HitTestBehavior.opaque,
                        onTap: () => setState(() {
                          _activeNoteId = selected ? null : note.id;
                        }),
                        child: AnimatedContainer(
                          duration: context
                              .venireMotionRole(VenireMotionRole.microEffect)
                              .duration,
                          curve: context
                              .venireMotionRole(VenireMotionRole.microEffect)
                              .curve,
                          decoration: BoxDecoration(
                            color: selected
                                ? scheme.primaryContainer.withValues(
                                    alpha: 0.56,
                                  )
                                : const Color(0x55FFF59D),
                            borderRadius: BorderRadius.circular(6),
                            border: Border.all(
                              color: selected
                                  ? scheme.primary
                                  : const Color(0xDDFBC02D),
                              width: selected ? 2.0 : 1.2,
                            ),
                          ),
                          alignment: Alignment.topLeft,
                          padding: const EdgeInsets.all(2),
                          child: Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 4,
                              vertical: 1,
                            ),
                            decoration: BoxDecoration(
                              color: scheme.surface.withValues(alpha: 0.85),
                              borderRadius: BorderRadius.circular(4),
                            ),
                            child: Text(
                              '${i + 1}',
                              style: TextStyle(
                                fontSize: 9,
                                fontWeight: FontWeight.w800,
                                color: scheme.onSurface,
                              ),
                            ),
                          ),
                        ),
                      ),
                    );
                  },
                ),
            Positioned(
              top: 8,
              left: 8,
              child: Material(
                color: _visible
                    ? scheme.primaryContainer.withValues(alpha: 0.92)
                    : scheme.surfaceContainerHigh.withValues(alpha: 0.88),
                shape: const StadiumBorder(),
                elevation: 2,
                clipBehavior: Clip.antiAlias,
                child: InkWell(
                  key: const ValueKey('ptilo_notes_overlay_toggle'),
                  onTap: () => setState(() {
                    _visible = !_visible;
                    if (!_visible) _activeNoteId = null;
                  }),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 5,
                    ),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        VenireAutoGlyphIcon.fromIconData(_visible
                              ? Icons.translate_rounded
                              : Icons.subtitles_off_outlined, size: 14, color: _visible
                              ? scheme.onPrimaryContainer
                              : scheme.onSurfaceVariant),
                        const SizedBox(width: 4),
                        Text(
                          '注释 ${widget.notes.length}',
                          style: Theme.of(context).textTheme.labelSmall
                              ?.copyWith(
                                fontWeight: FontWeight.w700,
                                color: _visible
                                    ? scheme.onPrimaryContainer
                                    : scheme.onSurfaceVariant,
                              ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
            if (_visible && activeNote != null)
              Positioned(
                left: 10,
                right: 10,
                bottom: 10,
                child: Material(
                  key: const ValueKey('ptilo_note_popover_card'),
                  color: scheme.surfaceContainerHighest.withValues(alpha: 0.96),
                  elevation: 6,
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(16),
                    side: BorderSide(
                      color: scheme.primary.withValues(alpha: 0.35),
                    ),
                  ),
                  child: Padding(
                    padding: const EdgeInsets.fromLTRB(12, 8, 8, 10),
                    child: Row(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Expanded(
                          child: PtiloDtextRichView(
                            markdown: activeNote.plainBody.isNotEmpty
                                ? activeNote.plainBody
                                : activeNote.body,
                            onTapLink: widget.onTapLink,
                          ),
                        ),
                        IconButton(
                          visualDensity: VisualDensity.compact,
                          onPressed: () => setState(() => _activeNoteId = null),
                          icon: const GlyphIcon(AppGlyphs.close, size: 16),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
          ],
        );
      },
    );
  }
}

/// 渲染 Rust `booru.parse_dtext` 生成的 Markdown 富文本（标题、引用、粗斜体、剧透、链接）。
class PtiloDtextRichView extends StatefulWidget {
  const PtiloDtextRichView({
    super.key,
    required this.markdown,
    this.onTapLink,
    this.maxLines,
  });

  final String markdown;
  final ValueChanged<String>? onTapLink;
  final int? maxLines;

  @override
  State<PtiloDtextRichView> createState() => _PtiloDtextRichViewState();
}

class _PtiloDtextRichViewState extends State<PtiloDtextRichView> {
  final Set<int> _revealedSpoilers = <int>{};
  final List<TapGestureRecognizer> _recognizers = [];

  @override
  void dispose() {
    for (final r in _recognizers) {
      r.dispose();
    }
    super.dispose();
  }

  void _resetRecognizers() {
    for (final r in _recognizers) {
      r.dispose();
    }
    _recognizers.clear();
  }

  List<InlineSpan> _parseInline(
    String text,
    TextStyle baseStyle,
    ColorScheme scheme,
    int lineSeed,
  ) {
    final pattern = RegExp(
      r'\[([^\]]+)\]\((https?://[^)\s]+)\)|\*\*([^*]+)\*\*|~~([^~]+)~~|\|\|([^|]+)\|\||`([^`]+)`|\*([^*]+)\*',
    );
    final spans = <InlineSpan>[];
    var cursor = 0;
    var matchIdx = 0;

    for (final m in pattern.allMatches(text)) {
      if (m.start > cursor) {
        spans.add(
          TextSpan(text: text.substring(cursor, m.start), style: baseStyle),
        );
      }
      final spoilerKey = lineSeed * 100 + matchIdx++;
      if (m.group(1) != null && m.group(2) != null) {
        final label = m.group(1)!;
        final href = m.group(2)!;
        final rec = TapGestureRecognizer()
          ..onTap = () {
            if (widget.onTapLink != null) {
              widget.onTapLink!(href);
            } else {
              Clipboard.setData(ClipboardData(text: href));
            }
          };
        _recognizers.add(rec);
        spans.add(
          TextSpan(
            text: label,
            recognizer: rec,
            style: baseStyle.copyWith(
              color: scheme.primary,
              fontWeight: FontWeight.w600,
              decoration: TextDecoration.underline,
            ),
          ),
        );
      } else if (m.group(3) != null) {
        spans.add(
          TextSpan(
            text: m.group(3),
            style: baseStyle.copyWith(fontWeight: FontWeight.w700),
          ),
        );
      } else if (m.group(4) != null) {
        spans.add(
          TextSpan(
            text: m.group(4),
            style: baseStyle.copyWith(decoration: TextDecoration.lineThrough),
          ),
        );
      } else if (m.group(5) != null) {
        final revealed = _revealedSpoilers.contains(spoilerKey);
        final rec = TapGestureRecognizer()
          ..onTap = () => setState(() {
            if (!revealed) {
              _revealedSpoilers.add(spoilerKey);
            } else {
              _revealedSpoilers.remove(spoilerKey);
            }
          });
        _recognizers.add(rec);
        spans.add(
          TextSpan(
            text: revealed ? m.group(5) : ' [剧透·点击查看] ',
            recognizer: rec,
            style: baseStyle.copyWith(
              backgroundColor: revealed
                  ? scheme.secondaryContainer.withValues(alpha: 0.45)
                  : scheme.onSurface.withValues(alpha: 0.16),
              color: revealed ? scheme.onSurface : scheme.onSurfaceVariant,
              fontWeight: revealed ? FontWeight.normal : FontWeight.w600,
            ),
          ),
        );
      } else if (m.group(6) != null) {
        spans.add(
          TextSpan(
            text: m.group(6),
            style: baseStyle.copyWith(
              fontFamily: 'monospace',
              backgroundColor: scheme.surfaceContainerHighest,
            ),
          ),
        );
      } else if (m.group(7) != null) {
        spans.add(
          TextSpan(
            text: m.group(7),
            style: baseStyle.copyWith(fontStyle: FontStyle.italic),
          ),
        );
      }
      cursor = m.end;
    }
    if (cursor < text.length) {
      spans.add(TextSpan(text: text.substring(cursor), style: baseStyle));
    }
    return spans;
  }

  @override
  Widget build(BuildContext context) {
    _resetRecognizers();
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final baseStyle =
        theme.textTheme.bodySmall?.copyWith(color: scheme.onSurface) ??
        TextStyle(fontSize: 12, color: scheme.onSurface);
    final lines = widget.markdown
        .replaceAll('\r\n', '\n')
        .split('\n')
        .where((l) => l.trim().isNotEmpty)
        .toList(growable: false);
    if (lines.isEmpty) return const SizedBox.shrink();

    final visibleLines = widget.maxLines != null && lines.length > widget.maxLines!
        ? lines.take(widget.maxLines!).toList(growable: false)
        : lines;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        for (var i = 0; i < visibleLines.length; i++)
          Builder(
            builder: (context) {
              final raw = visibleLines[i].trimRight();
              if (raw.startsWith('> ')) {
                return Container(
                  margin: const EdgeInsets.symmetric(vertical: 2),
                  padding: const EdgeInsets.only(left: 8, top: 2, bottom: 2),
                  decoration: BoxDecoration(
                    border: Border(
                      left: BorderSide(color: scheme.primary, width: 2.5),
                    ),
                  ),
                  child: Text.rich(
                    TextSpan(
                      children: _parseInline(
                        raw.substring(2),
                        baseStyle.copyWith(color: scheme.onSurfaceVariant),
                        scheme,
                        i,
                      ),
                    ),
                  ),
                );
              }
              final headingMatch = RegExp(r'^(#{1,6})\s+(.*)$').firstMatch(raw);
              if (headingMatch != null) {
                final text = headingMatch.group(2)!;
                return Padding(
                  padding: const EdgeInsets.only(top: 4, bottom: 2),
                  child: Text.rich(
                    TextSpan(
                      children: _parseInline(
                        text,
                        baseStyle.copyWith(
                          fontWeight: FontWeight.w800,
                          fontSize: (baseStyle.fontSize ?? 12) + 1.5,
                        ),
                        scheme,
                        i,
                      ),
                    ),
                  ),
                );
              }
              return Padding(
                padding: const EdgeInsets.symmetric(vertical: 1.5),
                child: Text.rich(
                  TextSpan(
                    children: _parseInline(raw, baseStyle, scheme, i),
                  ),
                ),
              );
            },
          ),
      ],
    );
  }
}

/// 展示 Rust `booru.extract_cloud_links` 提取的云盘外链与提取码 Bento 卡片。
class PtiloCloudLinksBentoCard extends StatelessWidget {
  const PtiloCloudLinksBentoCard({
    super.key,
    required this.links,
    this.onOpenUrl,
  });

  final List<PtiloCloudLinkItem> links;
  final ValueChanged<String>? onOpenUrl;

  static (IconData, String) _serviceMeta(String service) =>
      switch (service.toLowerCase()) {
        'google_drive' => (Icons.add_to_drive_rounded, 'Google Drive'),
        'mega' => (Icons.cloud_download_rounded, 'MEGA'),
        'dropbox' => (Icons.inventory_2_rounded, 'Dropbox'),
        'pixeldrain' => (Icons.photo_library_rounded, 'Pixeldrain'),
        'catbox' => (Icons.pets_rounded, 'Catbox'),
        'mediafire' => (Icons.local_fire_department_rounded, 'MediaFire'),
        'gofile' => (Icons.folder_zip_rounded, 'GoFile'),
        'terabox' => (Icons.cloud_queue_rounded, 'TeraBox'),
        'generic_video' => (Icons.ondemand_video_rounded, '直链视频'),
        _ => (Icons.link_rounded, service),
      };

  @override
  Widget build(BuildContext context) {
    if (links.isEmpty) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    return DetailBentoSurface(
      key: const ValueKey('ptilo_detail_cloud_links_card'),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          DetailBentoSectionHeader(
            title: '云盘外链与附件',
            countText: '${links.length}',
          ),
          const SizedBox(height: 8),
          for (final item in links) ...[
            Container(
              margin: const EdgeInsets.only(bottom: 6),
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
              decoration: BoxDecoration(
                color: scheme.surfaceContainerHigh.withValues(alpha: 0.75),
                borderRadius: BorderRadius.circular(14),
              ),
              child: Row(
                children: [
                  Container(
                    width: 32,
                    height: 32,
                    decoration: BoxDecoration(
                      color: scheme.primaryContainer,
                      borderRadius: BorderRadius.circular(10),
                    ),
                    alignment: Alignment.center,
                    child: VenireAutoGlyphIcon.fromIconData(_serviceMeta(item.service).$1, size: 17, color: scheme.onPrimaryContainer),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          item.title.isNotEmpty
                              ? item.title
                              : _serviceMeta(item.service).$2,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.labelMedium
                              ?.copyWith(fontWeight: FontWeight.w700),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          item.url,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.labelSmall
                              ?.copyWith(color: scheme.onSurfaceVariant),
                        ),
                        if (item.detectedCode != null &&
                            item.detectedCode!.isNotEmpty) ...[
                          const SizedBox(height: 4),
                          ActionChip(
                            key: ValueKey(
                              'ptilo_cloud_code_chip_${item.detectedCode}',
                            ),
                            visualDensity: VisualDensity.compact,
                            shape: const StadiumBorder(),
                            avatar: const GlyphIcon(AppGlyphs.key, fill: 1.0, size: 14),
                            label: Text('提取码: ${item.detectedCode}'),
                            onPressed: () {
                              Clipboard.setData(
                                ClipboardData(text: item.detectedCode!),
                              );
                              VenireToast.show(
                                context,
                                '已复制提取码: ${item.detectedCode}',
                                tone: VenireTone.success,
                              );
                            },
                          ),
                        ],
                      ],
                    ),
                  ),
                  IconButton.filledTonal(
                    tooltip: '复制链接',
                    visualDensity: VisualDensity.compact,
                    onPressed: () {
                      final target = item.directStreamUrl ?? item.url;
                      Clipboard.setData(ClipboardData(text: target));
                      onOpenUrl?.call(target);
                      VenireToast.show(
                        context,
                        '已复制外链地址',
                        tone: VenireTone.success,
                      );
                    },
                    icon: const GlyphIcon(AppGlyphs.copy, size: 16),
                  ),
                ],
              ),
            ),
          ],
        ],
      ),
    );
  }
}

/// 展示 Rust `booru.artist_commentary` 返回的画师说明（支持原文 / 译文切换 + DText 渲染）。
class PtiloArtistCommentaryBentoCard extends StatefulWidget {
  const PtiloArtistCommentaryBentoCard({
    super.key,
    required this.commentary,
    this.onTapLink,
  });

  final PtiloArtistCommentary commentary;
  final ValueChanged<String>? onTapLink;

  @override
  State<PtiloArtistCommentaryBentoCard> createState() =>
      _PtiloArtistCommentaryBentoCardState();
}

class _PtiloArtistCommentaryBentoCardState
    extends State<PtiloArtistCommentaryBentoCard> {
  late bool _showTranslated;

  @override
  void initState() {
    super.initState();
    _showTranslated = widget.commentary.hasTranslation;
  }

  @override
  void didUpdateWidget(covariant PtiloArtistCommentaryBentoCard oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.commentary.postId != widget.commentary.postId) {
      _showTranslated = widget.commentary.hasTranslation;
    }
  }

  @override
  Widget build(BuildContext context) {
    final cm = widget.commentary;
    if (!cm.hasOriginal && !cm.hasTranslation) return const SizedBox.shrink();
    final useTrans = _showTranslated && cm.hasTranslation;
    final title = useTrans ? cm.translatedTitle : cm.originalTitle;
    final body = useTrans
        ? (cm.translatedMarkdown.isNotEmpty
              ? cm.translatedMarkdown
              : cm.translatedDescription)
        : (cm.originalMarkdown.isNotEmpty
              ? cm.originalMarkdown
              : cm.originalDescription);

    return DetailBentoSurface(
      key: const ValueKey('ptilo_detail_artist_commentary_card'),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          DetailBentoSectionHeader(
            title: '画师说明',
            trailing: [
              if (cm.hasOriginal && cm.hasTranslation)
                DetailMiniPill(
                  key: const ValueKey('ptilo_commentary_lang_toggle'),
                  label: useTrans ? '译文' : '原文',
                  highlighted: useTrans,
                  onTap: () =>
                      setState(() => _showTranslated = !_showTranslated),
                ),
            ],
          ),
          if (title.trim().isNotEmpty) ...[
            const SizedBox(height: 6),
            Text(
              title.trim(),
              style: Theme.of(
                context,
              ).textTheme.labelLarge?.copyWith(fontWeight: FontWeight.w700),
            ),
          ],
          if (body.trim().isNotEmpty) ...[
            const SizedBox(height: 6),
            PtiloDtextRichView(markdown: body, onTapLink: widget.onTapLink),
          ],
        ],
      ),
    );
  }
}
