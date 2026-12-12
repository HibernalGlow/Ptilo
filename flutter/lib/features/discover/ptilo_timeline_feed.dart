import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// Builds localized [VenireTimelineLabels] for Ptilo feeds (ZH / EN).
VenireTimelineLabels ptiloTimelineLabels(BuildContext context) {
  final isZh = Localizations.localeOf(context).languageCode.startsWith('zh');
  return VenireTimelineLabels(
    today: ptiloL10n(context, '今天', 'Today'),
    yesterday: ptiloL10n(context, '昨天', 'Yesterday'),
    thisWeek: ptiloL10n(context, '本周', 'This week'),
    lastWeek: ptiloL10n(context, '上周', 'Last week'),
    thisMonth: ptiloL10n(context, '本月', 'This month'),
    unknownDate: ptiloL10n(context, '未标注日期', 'Undated'),
    unknownGroup: ptiloL10n(context, '其他', 'Other'),
    expandMore: ptiloL10n(context, '展开其余 {count} 项', '+{count} more'),
    collapse: ptiloL10n(context, '收起', 'Collapse'),
    selectSection: ptiloL10n(context, '选择该分组', 'Select section'),
    nonChronologicalNotice: ptiloL10n(
      context,
      '按已加载的 {count} 项分组',
      'Grouped from {count} loaded items',
    ),
    itemCount: ptiloL10n(context, '{count} 项', '{count} items'),
    groupCount: ptiloL10n(context, '{count} 组', '{count} groups'),
    formatDay: isZh
        ? (d) => '${d.year}年${d.month}月${d.day}日'
        : null,
    formatWeek: isZh
        ? (y, w) => '$y年 第$w周'
        : null,
    formatMonth: isZh
        ? (y, m) => '$y年$m月'
        : null,
    formatQuarter: isZh
        ? (y, q) => '$y年 Q$q'
        : null,
    formatYear: isZh
        ? (y) => '$y年'
        : null,
  );
}

String _mediaKindLabel(PtiloMediaLens lens, bool isZh) {
  return switch (lens) {
    PtiloMediaLens.illust => isZh ? '插画' : 'Illustration',
    PtiloMediaLens.manga => isZh ? '漫画' : 'Manga',
    PtiloMediaLens.ugoira => isZh ? '动图' : 'Ugoira',
    PtiloMediaLens.novel => isZh ? '小说' : 'Novel',
    PtiloMediaLens.all => isZh ? '全部' : 'All',
  };
}

/// Serializes [PtiloArtworkItem] into Rust `venire_timeline_core::TimelineItemInput` JSON.
Map<String, Object?> ptiloArtworkToTimelineJson(
  PtiloArtworkItem art, {
  required bool isZh,
  int? bookmarkedAtMs,
}) {
  final sourceKey = art.sourceId.trim().isEmpty ? 'pixiv' : art.sourceId.trim();
  return {
    'id': art.id,
    if (art.createDate.trim().isNotEmpty) 'createDate': art.createDate.trim(),
    if (bookmarkedAtMs != null && bookmarkedAtMs > 0)
      'bookmarkedAtMs': bookmarkedAtMs,
    if (art.artistId.trim().isNotEmpty) 'artistKey': art.artistId.trim(),
    if (art.artistName.trim().isNotEmpty) 'artistLabel': art.artistName.trim(),
    if (art.authorAvatarUrl.trim().isNotEmpty)
      'artistAvatarUrl': art.authorAvatarUrl.trim(),
    'sourceKey': sourceKey,
    'sourceLabel': sourceKey == 'pixiv' ? 'Pixiv' : sourceKey,
    'mediaKindKey': art.mediaType.apiValue,
    'mediaKindLabel': _mediaKindLabel(art.mediaType, isZh),
    if (art.seriesId != null) 'seriesKey': 'series:${art.seriesId}',
    if (art.seriesTitle != null && art.seriesTitle!.trim().isNotEmpty)
      'seriesLabel': art.seriesTitle!.trim(),
    'popularity': art.bookmarkCount,
  };
}

/// Thin Flutter Sliver host that delegates all timeline bucketing, sorting,
/// timezone calendar math, and incremental pagination strictly to the Rust
/// `timeline.build` / `timeline.append_page` RPCs, then renders via
/// [VenireSliverTimeline].
class PtiloTimelineFeedSliver extends StatefulWidget {
  const PtiloTimelineFeedSliver({
    super.key,
    required this.controller,
    required this.destination,
    required this.items,
    required this.config,
    required this.sectionGridBuilder,
    required this.fallbackFlatBuilder,
    this.swimlaneItemBuilder,
    this.bookmarkedAtMsOf,
    this.onSelectSection,
    this.onTapSubGroupHeader,
    this.horizontalPadding = 0,
  });

  final PtiloWorkspaceController controller;
  final String destination;
  final List<PtiloArtworkItem> items;
  final VenireTimelineConfig config;
  final VenireTimelineGridSliverBuilder<PtiloArtworkItem> sectionGridBuilder;
  final Widget Function(BuildContext context, List<PtiloArtworkItem> items)
  fallbackFlatBuilder;
  final VenireTimelineSwimlaneItemBuilder<PtiloArtworkItem>?
  swimlaneItemBuilder;
  final int? Function(PtiloArtworkItem item)? bookmarkedAtMsOf;
  final ValueChanged<VenireTimelineSection<PtiloArtworkItem>>? onSelectSection;
  final ValueChanged<VenireTimelineSubGroupBucket<PtiloArtworkItem>>?
  onTapSubGroupHeader;
  final double horizontalPadding;

  @override
  State<PtiloTimelineFeedSliver> createState() =>
      _PtiloTimelineFeedSliverState();
}

class _PtiloTimelineFeedSliverState extends State<PtiloTimelineFeedSliver> {
  int _requestGen = 0;
  int _lastSignature = 0;
  String? _lastDestination;
  VenireTimelineConfig? _lastConfig;
  List<PtiloArtworkItem> _lastItems = const [];
  List<Map<String, Object?>> _lastSerializedItems = const [];
  List<Map<String, Object?>> _rawSections = const [];
  bool _hasRustResult = false;
  bool _isZh = true;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final nextZh = Localizations.localeOf(context).languageCode.startsWith('zh');
    final localeChanged = nextZh != _isZh;
    _isZh = nextZh;
    _syncFromRust(force: localeChanged && _hasRustResult);
  }

  @override
  void didUpdateWidget(covariant PtiloTimelineFeedSliver oldWidget) {
    super.didUpdateWidget(oldWidget);
    _syncFromRust();
  }

  int _computeSignature(
    String destination,
    VenireTimelineConfig config,
    List<PtiloArtworkItem> items,
  ) {
    var acc = Object.hash(destination, config, items.length);
    for (var i = 0; i < items.length; i++) {
      final item = items[i];
      acc = Object.hash(acc, item.id, item.createDate, item.bookmarkCount);
    }
    return acc;
  }

  bool _isStrictPrefixAppend(
    List<PtiloArtworkItem> prev,
    List<PtiloArtworkItem> next,
  ) {
    if (prev.isEmpty || next.length <= prev.length) return false;
    for (var i = 0; i < prev.length; i++) {
      if (prev[i].id != next[i].id) return false;
    }
    return true;
  }

  void _syncFromRust({bool force = false}) {
    if (!widget.config.enabled || widget.items.isEmpty) {
      if (_hasRustResult || _rawSections.isNotEmpty) {
        _requestGen++;
        _lastSignature = 0;
        _lastItems = const [];
        _lastSerializedItems = const [];
        _rawSections = const [];
        _hasRustResult = false;
      }
      return;
    }

    final sig = _computeSignature(
      widget.destination,
      widget.config,
      widget.items,
    );
    if (!force && sig == _lastSignature) return;

    final canIncrementalAppend =
        !force &&
        _hasRustResult &&
        _rawSections.isNotEmpty &&
        _lastDestination == widget.destination &&
        _lastConfig == widget.config &&
        _isStrictPrefixAppend(_lastItems, widget.items);

    final itemsSnapshot = List<PtiloArtworkItem>.of(widget.items);
    final configSnapshot = widget.config;
    final destSnapshot = widget.destination;
    final now = DateTime.now();
    final nowMs = now.millisecondsSinceEpoch;
    final tzOffsetSeconds = now.timeZoneOffset.inSeconds;

    final List<Map<String, Object?>> serializedAll;
    final Future<Map<String, Object?>> rpcFuture;

    if (canIncrementalAppend) {
      final appended = [
        for (var i = _lastItems.length; i < itemsSnapshot.length; i++)
          ptiloArtworkToTimelineJson(
            itemsSnapshot[i],
            isZh: _isZh,
            bookmarkedAtMs: widget.bookmarkedAtMsOf?.call(itemsSnapshot[i]),
          ),
      ];
      serializedAll = [..._lastSerializedItems, ...appended];
      rpcFuture = widget.controller.client.appendTimelinePageRust(
        existingSections: _rawSections,
        existingItems: _lastSerializedItems,
        newItems: appended,
        destination: destSnapshot,
        config: configSnapshot.toJson(),
        nowMs: nowMs,
        tzOffsetSeconds: tzOffsetSeconds,
      );
    } else {
      serializedAll = [
        for (final item in itemsSnapshot)
          ptiloArtworkToTimelineJson(
            item,
            isZh: _isZh,
            bookmarkedAtMs: widget.bookmarkedAtMsOf?.call(item),
          ),
      ];
      rpcFuture = widget.controller.client.buildTimelineRust(
        items: serializedAll,
        destination: destSnapshot,
        config: configSnapshot.toJson(),
        nowMs: nowMs,
        tzOffsetSeconds: tzOffsetSeconds,
      );
    }

    _lastSignature = sig;
    _lastDestination = destSnapshot;
    _lastConfig = configSnapshot;
    final gen = ++_requestGen;

    rpcFuture
        .then((res) {
          if (!mounted || gen != _requestGen) return;
          final rawList = res['sections'] as List<Object?>? ?? const [];
          final parsedMaps = <Map<String, Object?>>[
            for (final entry in rawList)
              if (entry is Map) entry.map((k, v) => MapEntry('$k', v)),
          ];
          setState(() {
            _lastItems = itemsSnapshot;
            _lastSerializedItems = serializedAll;
            _rawSections = parsedMaps;
            _hasRustResult = true;
          });
        })
        .catchError((_) {
          // Offline / mock transport without Rust engine: keep graceful flat fallback.
        });
  }

  @override
  Widget build(BuildContext context) {
    if (!widget.config.enabled || !_hasRustResult || _rawSections.isEmpty) {
      return widget.fallbackFlatBuilder(context, widget.items);
    }

    final itemsById = <String, PtiloArtworkItem>{
      for (final item in widget.items) item.id: item,
    };
    final labels = ptiloTimelineLabels(context);
    final sections = VenireTimelineSection.decodeRustSections<PtiloArtworkItem>(
      _rawSections,
      itemsById: itemsById,
      labels: labels,
    );
    if (sections.isEmpty) {
      return widget.fallbackFlatBuilder(context, widget.items);
    }

    final capabilities = widget.controller.timelineCapabilitiesFor(
      widget.destination,
    );

    return VenireSliverTimeline<PtiloArtworkItem>(
      sections: sections,
      config: widget.config,
      labels: labels,
      isChronologicalSource: capabilities.isChronologicalSource,
      horizontalPadding: widget.horizontalPadding,
      sectionGridBuilder: widget.sectionGridBuilder,
      swimlaneItemBuilder: widget.swimlaneItemBuilder,
      subGroupAvatarBuilder:
          widget.config.subGroup == VenireTimelineSubGroup.artist
          ? (context, group) => PtiloAvatarImage(
              url: group.avatarUrl ?? '',
              name: group.title,
              client: widget.controller.client,
              size: 22,
            )
          : null,
      onSelectSection: widget.onSelectSection,
      onTapSubGroupHeader: widget.onTapSubGroupHeader,
    );
  }
}
