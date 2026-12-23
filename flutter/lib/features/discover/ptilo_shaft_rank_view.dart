import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_shaft_rank_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_shaft_rank_models.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// Full-featured Shaft Rankings drilldown page powered exclusively by the
/// pure-Rust `shaft_discover.*` backend (zero Kotlin fallback).
class PtiloShaftRankView extends StatefulWidget {
  const PtiloShaftRankView({
    super.key,
    required this.controller,
    required this.initialChannel,
    required this.onBack,
    required this.onOpenDetail,
    required this.onOpenArtist,
    required this.onOpenTagSearch,
  });

  final PtiloWorkspaceController controller;
  final PtiloShaftRankChannel initialChannel;
  final VoidCallback onBack;
  final void Function(PtiloArtworkItem art, {int page}) onOpenDetail;
  final void Function(String artistId, String artistName) onOpenArtist;
  final ValueChanged<String> onOpenTagSearch;

  @override
  State<PtiloShaftRankView> createState() => _PtiloShaftRankViewState();
}

class _PtiloShaftRankViewState extends State<PtiloShaftRankView> {
  late PtiloShaftRankChannel _channel;
  String _workType = 'illust';
  String _seriesType = 'manga';
  String _window = 'week';
  String _screen = 'phone';
  String? _selectedYear;
  String? _selectedMonth;
  String? _selectedTag;
  final TextEditingController _searchController = TextEditingController();

  bool _loading = false;
  bool _loadingMore = false;
  String? _error;
  String? _nextCursor;
  int _loadEpoch = 0;

  List<PtiloShaftArtistRankItem> _artists = const [];
  List<PtiloShaftTrendingArtistItem> _trendingArtists = const [];
  List<PtiloShaftSeriesRankItem> _series = const [];
  List<PtiloArtworkItem> _works = const [];

  @override
  void initState() {
    super.initState();
    _channel = widget.initialChannel;
    if (_channel == PtiloShaftRankChannel.longNovel) {
      _workType = 'novel';
    }
    _load(refresh: false);
  }

  @override
  void didUpdateWidget(covariant PtiloShaftRankView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.initialChannel != widget.initialChannel) {
      _selectChannel(widget.initialChannel);
    }
  }

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  void _selectChannel(PtiloShaftRankChannel next) {
    if (_channel == next) return;
    setState(() {
      _channel = next;
      if (next == PtiloShaftRankChannel.longNovel) {
        _workType = 'novel';
      } else if (_workType == 'novel' && !next.supportsTypeFilter) {
        _workType = 'illust';
      }
      _nextCursor = null;
      _error = null;
    });
    _load(refresh: false);
  }

  Future<void> _load({required bool refresh, bool append = false}) async {
    if (append && (_loadingMore || _loading || (_nextCursor ?? '').isEmpty)) {
      return;
    }
    final epoch = ++_loadEpoch;
    setState(() {
      if (append) {
        _loadingMore = true;
      } else {
        _loading = true;
        _error = null;
      }
    });

    final c = widget.controller;
    final followed = c.followedArtistIds;
    final bookmarked = c.bookmarkedIds;
    final muted = c.mutedTags.toSet();
    final int? accountId = null;

    try {
      final cursor = append ? _nextCursor : null;
      if (_channel.isArtistRank) {
        final sort = _channel == PtiloShaftRankChannel.artistAvg
            ? 'avg'
            : 'total';
        final data = await c.client.fetchShaftArtistRanksRust(
          sort: sort,
          cursor: cursor,
          forceRefresh: refresh,
        );
        if (!mounted || epoch != _loadEpoch) return;
        final rawItems = data['items'] as List<Object?>? ?? const [];
        final parsed = [
          for (final item in rawItems.whereType<Map<Object?, Object?>>())
            PtiloShaftArtistRankItem.fromJson(
              item.cast<String, Object?>(),
              followedArtistIds: followed,
              bookmarkedIds: bookmarked,
              mutedTags: muted,
              accountId: accountId,
            ),
        ];
        final backendErr = data['error'] as String?;
        setState(() {
          _artists = append ? [..._artists, ...parsed] : parsed;
          _nextCursor = data['nextCursor'] as String?;
          _error = parsed.isEmpty && !append ? backendErr : null;
          _loading = false;
          _loadingMore = false;
        });
      } else if (_channel.isTrendingArtist) {
        final data = await c.client.fetchShaftTrendingArtistsRust(
          window: _window,
          cursor: cursor,
          forceRefresh: refresh,
        );
        if (!mounted || epoch != _loadEpoch) return;
        final rawItems = data['items'] as List<Object?>? ?? const [];
        final parsed = [
          for (final item in rawItems.whereType<Map<Object?, Object?>>())
            PtiloShaftTrendingArtistItem.fromJson(item.cast<String, Object?>()),
        ];
        final backendErr = data['error'] as String?;
        setState(() {
          _trendingArtists = append ? [..._trendingArtists, ...parsed] : parsed;
          _nextCursor = data['nextCursor'] as String?;
          _error = parsed.isEmpty && !append ? backendErr : null;
          _loading = false;
          _loadingMore = false;
        });
      } else if (_channel.isSeriesRank) {
        final data = await c.client.fetchShaftSeriesRanksRust(
          type: _seriesType,
          cursor: cursor,
          forceRefresh: refresh,
        );
        if (!mounted || epoch != _loadEpoch) return;
        final rawItems = data['items'] as List<Object?>? ?? const [];
        final parsed = [
          for (final item in rawItems.whereType<Map<Object?, Object?>>())
            PtiloShaftSeriesRankItem.fromJson(
              item.cast<String, Object?>(),
              followedArtistIds: followed,
              bookmarkedIds: bookmarked,
              mutedTags: muted,
              accountId: accountId,
            ),
        ];
        final backendErr = data['error'] as String?;
        setState(() {
          _series = append ? [..._series, ...parsed] : parsed;
          _nextCursor = data['nextCursor'] as String?;
          _error = parsed.isEmpty && !append ? backendErr : null;
          _loading = false;
          _loadingMore = false;
        });
      } else {
        final effectiveType = _channel == PtiloShaftRankChannel.longNovel
            ? 'novel'
            : _channel == PtiloShaftRankChannel.ugoira ||
                    _channel == PtiloShaftRankChannel.wallpaper
                ? 'illust'
                : _workType;
        final effectiveChannel = _channel == PtiloShaftRankChannel.era &&
                (_selectedMonth ?? '').isNotEmpty
            ? 'month_rank'
            : _channel.apiChannel;
        final data = await c.client.fetchShaftWorkRanksRust(
          channel: effectiveChannel,
          type: effectiveType,
          window: _channel.supportsWindowFilter ? _window : null,
          screen: _channel.supportsScreenFilter ? _screen : null,
          year: _channel.supportsEraPicker ? _selectedYear : null,
          month: _channel.supportsEraPicker ? _selectedMonth : null,
          tag: _channel.supportsTagPicker ? _selectedTag : null,
          query: _channel.supportsSearch ? _searchController.text.trim() : null,
          cursor: cursor,
          forceRefresh: refresh,
        );
        if (!mounted || epoch != _loadEpoch) return;
        final rawItems = data['items'] as List<Object?>? ?? const [];
        final parsed = [
          for (final item in rawItems.whereType<Map<Object?, Object?>>())
            parseShaftArtworkItem(
              item.cast<String, Object?>(),
              followedArtistIds: followed,
              bookmarkedIds: bookmarked,
              mutedTags: muted,
              accountId: accountId,
            ),
        ];
        final backendErr = data['error'] as String?;
        setState(() {
          _works = append ? [..._works, ...parsed] : parsed;
          _nextCursor = data['nextCursor'] as String?;
          _error = parsed.isEmpty && !append ? backendErr : null;
          _loading = false;
          _loadingMore = false;
        });
      }
    } catch (e) {
      if (!mounted || epoch != _loadEpoch) return;
      setState(() {
        _error = e.toString();
        _loading = false;
        _loadingMore = false;
      });
    }
  }

  Future<void> _openEraPicker() async {
    final c = widget.controller;
    List<PtiloShaftEraBucket> years = const [];
    List<PtiloShaftEraBucket> months = const [];
    try {
      final results = await Future.wait([
        c.client.fetchShaftDiscoverYearsRust(type: _workType),
        c.client.fetchShaftDiscoverMonthsRust(type: _workType),
      ]);
      final rawYears = results[0]['items'] as List<Object?>? ?? const [];
      final rawMonths = results[1]['items'] as List<Object?>? ?? const [];
      years = [
        for (final item in rawYears.whereType<Map<Object?, Object?>>())
          PtiloShaftEraBucket.fromJson(
            item.cast<String, Object?>(),
            key: 'year',
          ),
      ];
      months = [
        for (final item in rawMonths.whereType<Map<Object?, Object?>>())
          PtiloShaftEraBucket.fromJson(
            item.cast<String, Object?>(),
            key: 'month',
          ),
      ];
    } catch (_) {
      final nowYear = DateTime.now().year;
      years = [
        for (var y = nowYear; y >= 2008; y--)
          PtiloShaftEraBucket(value: '$y', count: 0),
      ];
      months = const [];
    }
    if (!mounted) return;
    String? draftYear = _selectedYear;
    String? draftMonth = _selectedMonth;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => StatefulBuilder(
        builder: (context, setDialogState) => AlertDialog(
          title: const Text('选择年代与月份'),
          content: SizedBox(
            width: 420,
            child: SingleChildScrollView(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(
                    '年份',
                    style: Theme.of(context).textTheme.labelLarge?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    children: [
                      ChoiceChip(
                        label: const Text('全部年份'),
                        selected: draftYear == null && draftMonth == null,
                        onSelected: (_) => setDialogState(() {
                          draftYear = null;
                          draftMonth = null;
                        }),
                      ),
                      for (final y in years)
                        ChoiceChip(
                          label: Text(
                            y.count > 0
                                ? '${y.value} (${formatShaftCompactCount(y.count)})'
                                : y.value,
                          ),
                          selected: draftYear == y.value,
                          onSelected: (_) => setDialogState(() {
                            draftYear = y.value;
                            draftMonth = null;
                          }),
                        ),
                    ],
                  ),
                  if (months.isNotEmpty) ...[
                    const SizedBox(height: 14),
                    Text(
                      '按月份',
                      style: Theme.of(context).textTheme.labelLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      children: [
                        for (final m in months.take(24))
                          ChoiceChip(
                            label: Text(
                              m.count > 0
                                  ? '${m.value} (${formatShaftCompactCount(m.count)})'
                                  : m.value,
                            ),
                            selected: draftMonth == m.value,
                            onSelected: (_) => setDialogState(() {
                              draftMonth = m.value;
                              draftYear = null;
                            }),
                          ),
                      ],
                    ),
                  ],
                ],
              ),
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(context).pop(false),
              child: const Text('取消'),
            ),
            FilledButton(
              onPressed: () => Navigator.of(context).pop(true),
              child: const Text('应用'),
            ),
          ],
        ),
      ),
    );
    if (confirmed == true && mounted) {
      setState(() {
        _selectedYear = draftYear;
        _selectedMonth = draftMonth;
      });
      _load(refresh: false);
    }
  }

  Future<void> _openTagPicker() async {
    final c = widget.controller;
    final queryCtrl = TextEditingController();
    List<PtiloShaftTagBucket> tags = const [];
    bool loadingTags = true;

    Future<void> fetchTags(
      String q,
      void Function(VoidCallback) setDialogState,
    ) async {
      setDialogState(() => loadingTags = true);
      try {
        final data = await c.client.fetchShaftDiscoverTagsRust(
          type: _workType,
          query: q.trim().isEmpty ? null : q.trim(),
        );
        final rawTags = data['items'] as List<Object?>? ?? const [];
        tags = [
          for (final item in rawTags.whereType<Map<Object?, Object?>>())
            PtiloShaftTagBucket.fromJson(item.cast<String, Object?>()),
        ];
      } catch (_) {
        tags = const [];
      }
      setDialogState(() => loadingTags = false);
    }

    final picked = await showDialog<String?>(
      context: context,
      builder: (context) {
        var initialized = false;
        return StatefulBuilder(
          builder: (context, setDialogState) {
            if (!initialized) {
              initialized = true;
              fetchTags('', setDialogState);
            }
            return AlertDialog(
              title: const Text('选择标签榜标签'),
              content: SizedBox(
                width: 440,
                height: 360,
                child: Column(
                  children: [
                    TextField(
                      controller: queryCtrl,
                      decoration: InputDecoration(
                        hintText: '搜索标签...',
                        prefixIcon: const Icon(Icons.search_rounded),
                        isDense: true,
                        border: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(14),
                        ),
                      ),
                      onSubmitted: (v) => fetchTags(v, setDialogState),
                    ),
                    const SizedBox(height: 10),
                    Expanded(
                      child: loadingTags
                          ? const Center(child: CircularProgressIndicator())
                          : tags.isEmpty
                              ? const Center(child: Text('未找到匹配标签'))
                              : SingleChildScrollView(
                                  child: Wrap(
                                    spacing: 6,
                                    runSpacing: 6,
                                    children: [
                                      ActionChip(
                                        label: const Text('清除标签'),
                                        onPressed: () =>
                                            Navigator.of(context).pop(''),
                                      ),
                                      for (final t in tags)
                                        ChoiceChip(
                                          label: Text(
                                            t.count > 0
                                                ? '${t.displayLabel} (${formatShaftCompactCount(t.count)})'
                                                : t.displayLabel,
                                          ),
                                          selected: _selectedTag == t.tag,
                                          onSelected: (_) =>
                                              Navigator.of(context).pop(t.tag),
                                        ),
                                    ],
                                  ),
                                ),
                    ),
                  ],
                ),
              ),
              actions: [
                TextButton(
                  onPressed: () => Navigator.of(context).pop(null),
                  child: const Text('取消'),
                ),
              ],
            );
          },
        );
      },
    );
    queryCtrl.dispose();
    if (picked != null && mounted) {
      setState(() => _selectedTag = picked.isEmpty ? null : picked);
      _load(refresh: false);
    }
  }

  Widget _buildFilterRow(BuildContext context) {
    final controls = <Widget>[];

    if (_channel.supportsTypeFilter) {
      controls.add(
        ConnectedButtonGroup.singleSelect<String>(
          key: const ValueKey('shaft_rank_work_type_group'),
          size: ConnectedButtonSize.s,
          height: kPtiloConnectedTabHeight,
          selected: _workType,
          options: const [
            ConnectedButtonOption(value: 'illust', label: Text('插画')),
            ConnectedButtonOption(value: 'manga', label: Text('漫画')),
            ConnectedButtonOption(value: 'novel', label: Text('小说')),
          ],
          onChanged: (next) {
            setState(() => _workType = next);
            _load(refresh: false);
          },
        ),
      );
    }

    if (_channel.isSeriesRank) {
      controls.add(
        ConnectedButtonGroup.singleSelect<String>(
          key: const ValueKey('shaft_rank_series_type_group'),
          size: ConnectedButtonSize.s,
          height: kPtiloConnectedTabHeight,
          selected: _seriesType,
          options: const [
            ConnectedButtonOption(value: 'manga', label: Text('漫画系列')),
            ConnectedButtonOption(value: 'novel', label: Text('小说系列')),
          ],
          onChanged: (next) {
            setState(() => _seriesType = next);
            _load(refresh: false);
          },
        ),
      );
    }

    if (_channel.isTrendingArtist || _channel.supportsWindowFilter) {
      controls.add(
        ConnectedButtonGroup.singleSelect<String>(
          key: const ValueKey('shaft_rank_window_group'),
          size: ConnectedButtonSize.s,
          height: kPtiloConnectedTabHeight,
          selected: _window,
          options: const [
            ConnectedButtonOption(value: 'day', label: Text('24小时')),
            ConnectedButtonOption(value: 'week', label: Text('本周')),
            ConnectedButtonOption(value: 'month', label: Text('本月')),
          ],
          onChanged: (next) {
            setState(() => _window = next);
            _load(refresh: false);
          },
        ),
      );
    }

    if (_channel.supportsScreenFilter) {
      controls.add(
        ConnectedButtonGroup.singleSelect<String>(
          key: const ValueKey('shaft_rank_screen_group'),
          size: ConnectedButtonSize.s,
          height: kPtiloConnectedTabHeight,
          selected: _screen,
          options: const [
            ConnectedButtonOption(value: 'phone', label: Text('手机竖屏')),
            ConnectedButtonOption(value: 'desktop', label: Text('桌面横屏')),
          ],
          onChanged: (next) {
            setState(() => _screen = next);
            _load(refresh: false);
          },
        ),
      );
    }

    if (_channel.supportsEraPicker) {
      final eraText = _selectedMonth != null
          ? _selectedMonth!
          : _selectedYear != null
              ? '${_selectedYear!}年'
              : '选择年代 / 月份';
      controls.add(
        FilledButton.tonalIcon(
          key: const ValueKey('shaft_rank_era_picker_btn'),
          onPressed: _openEraPicker,
          icon: const Icon(Icons.calendar_month_rounded, size: 16),
          label: Text(eraText),
        ),
      );
    }

    if (_channel.supportsTagPicker) {
      controls.add(
        FilledButton.tonalIcon(
          key: const ValueKey('shaft_rank_tag_picker_btn'),
          onPressed: _openTagPicker,
          icon: const Icon(Icons.local_offer_rounded, size: 16),
          label: Text(_selectedTag != null ? '#$_selectedTag' : '选择标签'),
        ),
      );
    }

    if (_channel.supportsSearch) {
      controls.add(
        SizedBox(
          width: 220,
          height: kPtiloConnectedTabHeight,
          child: TextField(
            key: const ValueKey('shaft_rank_search_input'),
            controller: _searchController,
            textInputAction: TextInputAction.search,
            decoration: InputDecoration(
              hintText: '在收藏榜内搜索...',
              prefixIcon: const Icon(Icons.search_rounded, size: 18),
              isDense: true,
              contentPadding: const EdgeInsets.symmetric(
                horizontal: 10,
                vertical: 8,
              ),
              border: OutlineInputBorder(
                borderRadius: BorderRadius.circular(999),
              ),
            ),
            onSubmitted: (_) => _load(refresh: false),
          ),
        ),
      );
    }

    if (controls.isEmpty) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(top: 10),
      child: Wrap(
        spacing: 8,
        runSpacing: 8,
        crossAxisAlignment: WrapCrossAlignment.center,
        children: controls,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return LayoutBuilder(
      builder: (context, constraints) {
        final width = constraints.maxWidth.isFinite && constraints.maxWidth > 0
            ? constraints.maxWidth
            : MediaQuery.sizeOf(context).width;
        final isCompact = width < 600;
        final horizontalPad = isCompact ? 14.0 : 20.0;

        return CustomScrollView(
          key: const ValueKey('ptilo_shaft_rank_page'),
          slivers: [
            SliverPadding(
              padding: EdgeInsets.fromLTRB(
                horizontalPad,
                isCompact ? 10 : kPtiloDesktopHeaderInset,
                horizontalPad,
                12,
              ),
              sliver: SliverToBoxAdapter(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Row(
                      children: [
                        IconButton.filledTonal(
                          key: const ValueKey('ptilo_shaft_rank_back'),
                          style: IconButton.styleFrom(
                            fixedSize: const Size.square(
                              kPtiloConnectedTabHeight,
                            ),
                            padding: EdgeInsets.zero,
                          ),
                          onPressed: widget.onBack,
                          icon: const GlyphIcon(AppGlyphs.arrowBack, size: 20),
                        ),
                        const SizedBox(width: 10),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                _channel.label,
                                style: textTheme.titleLarge?.copyWith(
                                  fontWeight: FontWeight.w900,
                                ),
                              ),
                              Text(
                                _channel.subtitle,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: textTheme.bodySmall?.copyWith(
                                  color: scheme.onSurfaceVariant,
                                ),
                              ),
                            ],
                          ),
                        ),
                        IconButton.filledTonal(
                          key: const ValueKey('ptilo_shaft_rank_refresh'),
                          tooltip: '刷新榜单',
                          onPressed: () => _load(refresh: true),
                          icon: const Icon(Icons.refresh_rounded, size: 20),
                        ),
                      ],
                    ),
                    const SizedBox(height: 10),
                    SingleChildScrollView(
                      scrollDirection: Axis.horizontal,
                      child: Row(
                        children: [
                          for (final ch in PtiloShaftRankChannel.values) ...[
                            FilterChip(
                              key: ValueKey('shaft_channel_tab_${ch.id}'),
                              selected: _channel == ch,
                              avatar: Icon(ch.icon, size: 16),
                              label: Text(ch.shortLabel),
                              onSelected: (_) => _selectChannel(ch),
                            ),
                            const SizedBox(width: 6),
                          ],
                        ],
                      ),
                    ),
                    _buildFilterRow(context),
                  ],
                ),
              ),
            ),
            if (_loading)
              const SliverFillRemaining(
                hasScrollBody: false,
                child: Center(child: CircularProgressIndicator()),
              )
            else if (_error != null)
              SliverFillRemaining(
                hasScrollBody: false,
                child: Center(
                  child: Padding(
                    padding: const EdgeInsets.all(24),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Icon(
                          Icons.cloud_off_rounded,
                          size: 40,
                          color: scheme.error,
                        ),
                        const SizedBox(height: 10),
                        Text(
                          '加载 Shaft 榜单失败',
                          style: textTheme.titleMedium?.copyWith(
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                        const SizedBox(height: 6),
                        Text(
                          _error!,
                          textAlign: TextAlign.center,
                          style: textTheme.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                        const SizedBox(height: 14),
                        FilledButton.tonal(
                          onPressed: () => _load(refresh: true),
                          child: const Text('重试'),
                        ),
                      ],
                    ),
                  ),
                ),
              )
            else ...[
              _buildBodySliver(context, c, horizontalPad),
              if ((_nextCursor ?? '').isNotEmpty)
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(
                    horizontalPad,
                    12,
                    horizontalPad,
                    isCompact ? 96 : 28,
                  ),
                  sliver: SliverToBoxAdapter(
                    child: Center(
                      child: FilledButton.tonal(
                        key: const ValueKey('ptilo_shaft_rank_load_more'),
                        onPressed: _loadingMore
                            ? null
                            : () => _load(refresh: false, append: true),
                        child: _loadingMore
                            ? const SizedBox(
                                width: 16,
                                height: 16,
                                child: CircularProgressIndicator(
                                  strokeWidth: 2,
                                ),
                              )
                            : const Text('加载更多'),
                      ),
                    ),
                  ),
                )
              else
                SliverToBoxAdapter(
                  child: SizedBox(height: isCompact ? 96 : 28),
                ),
            ],
          ],
        );
      },
    );
  }

  Widget _buildBodySliver(
    BuildContext context,
    PtiloWorkspaceController c,
    double horizontalPad,
  ) {
    if (_channel.isArtistRank) {
      if (_artists.isEmpty) {
        return const SliverFillRemaining(
          hasScrollBody: false,
          child: Center(child: Text('暂无画师榜单数据')),
        );
      }
      final sortMode = _channel == PtiloShaftRankChannel.artistAvg
          ? 'avg'
          : 'total';
      return SliverPadding(
        padding: EdgeInsets.symmetric(horizontal: horizontalPad),
        sliver: SliverList.separated(
          itemCount: _artists.length,
          separatorBuilder: (_, _) => const SizedBox(height: 10),
          itemBuilder: (context, index) => PtiloShaftArtistRankCard(
            rank: index + 1,
            item: _artists[index],
            sortMode: sortMode,
            client: c.client,
            onOpenArtist: widget.onOpenArtist,
            onOpenDetail: (art) => widget.onOpenDetail(art),
          ),
        ),
      );
    }

    if (_channel.isTrendingArtist) {
      if (_trendingArtists.isEmpty) {
        return const SliverFillRemaining(
          hasScrollBody: false,
          child: Center(child: Text('暂无人气画师数据')),
        );
      }
      return SliverPadding(
        padding: EdgeInsets.symmetric(horizontal: horizontalPad),
        sliver: SliverList.separated(
          itemCount: _trendingArtists.length,
          separatorBuilder: (_, _) => const SizedBox(height: 8),
          itemBuilder: (context, index) => PtiloShaftTrendingArtistCard(
            rank: index + 1,
            item: _trendingArtists[index],
            client: c.client,
            onOpenArtist: widget.onOpenArtist,
          ),
        ),
      );
    }

    if (_channel.isSeriesRank) {
      if (_series.isEmpty) {
        return const SliverFillRemaining(
          hasScrollBody: false,
          child: Center(child: Text('暂无系列榜单数据')),
        );
      }
      return SliverPadding(
        padding: EdgeInsets.symmetric(horizontal: horizontalPad),
        sliver: SliverList.separated(
          itemCount: _series.length,
          separatorBuilder: (_, _) => const SizedBox(height: 10),
          itemBuilder: (context, index) => PtiloShaftSeriesRankCard(
            rank: index + 1,
            item: _series[index],
            client: c.client,
            onOpenArtist: widget.onOpenArtist,
            onOpenDetail: (art) => widget.onOpenDetail(art),
          ),
        ),
      );
    }

    if (_works.isEmpty) {
      return const SliverFillRemaining(
        hasScrollBody: false,
        child: Center(child: Text('暂无榜单作品')),
      );
    }

    return SliverPadding(
      padding: EdgeInsets.symmetric(horizontal: horizontalPad),
      sliver: SliverLayoutBuilder(
        builder: (context, constraints) {
          final spacing = resolvePtiloGridSpacing(context, fallback: 10);
          final cols = resolvePtiloWaterfallColumns(
            context,
            width: constraints.crossAxisExtent,
            layoutMode: PtiloFeedLayoutMode.masonry,
            densityOffset: c.densityOffset,
          );
          return PtiloSliverMasonryGrid<PtiloArtworkItem>(
            items: _works,
            columnCount: cols,
            mainAxisSpacing: spacing,
            crossAxisSpacing: spacing,
            itemBuilder: (context, art, _) => PtiloOverlayArtworkCard(
              artwork: art,
              onOpenInBubble: () => c.pinArtworkToBubble(art),
              client: c.client,
              sourcePrefix: 'shaft_${_channel.id}',
              bookmarkCue: c.bookmarkCue,
              bookmarked: c.bookmarkedIds.contains(art.id),
              isKept: c.keptIds.contains(art.numericId),
              infoStyle: c.cardInfoStyle,
              enableMultiCarousel: c.masonryMultiImageCarousel,
              enableDragFollow: c.cardDragFollow,
              aspectRatio: computePtiloAspectRatioOrNull(
                width: art.width,
                height: art.height,
                mode: c.cardAspectMode,
              ),
              favoriteTags: c.favoriteTags,
              blockedTags: c.mutedTags.toSet(),
              onOpenDetail: () => widget.onOpenDetail(art),
              onToggleBookmark: () => c.toggleBookmark(art),
              onToggleKeep: () => c.toggleKeep(art),
              onOpenArtist: () =>
                  widget.onOpenArtist(art.artistId, art.artistName),
              onQuickDownload: () => c.enqueueDownload(art),
              onToggleFavoriteTag: c.toggleFavoriteTag,
              onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
                  ? c.removeMuteTag(tag)
                  : c.addMuteTag(tag),
              onSearchTagFromMenu: widget.onOpenTagSearch,
            ),
          );
        },
      ),
    );
  }
}
