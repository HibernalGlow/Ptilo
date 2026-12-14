part of 'ptilo_unified_collection_filter_sheet.dart';

class _UnifiedFilterContentState extends _UnifiedFilterState {
  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final activeCount = _computeActiveCount();

    Widget bentoCard(Widget content) => Container(
      margin: const EdgeInsets.only(bottom: 10),
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: scheme.surfaceContainer,
        borderRadius: BorderRadius.circular(18),
      ),
      child: content,
    );

    Widget tonalPillRow(
      List<(String, String, IconData?)> items,
      String current,
      ValueChanged<String> onSelect, {
      String? toggleOffValue,
      Set<String> disabledValues = const <String>{},
      ValueChanged<String>? onDisabledTap,
      String? keyPrefix,
    }) => _UnifiedFilterPillRow(
      items: items,
      current: current,
      onSelect: onSelect,
      toggleOffValue: toggleOffValue,
      disabledValues: disabledValues,
      onDisabledTap: onDisabledTap,
      keyPrefix: keyPrefix,
    );

    final tr = ptiloSettingTranslations(context);
    final hasDateFilter =
        _isSearchMode &&
        hasActiveSearchDateFilter(
          timeRange: _filter.timeRange,
          startDate: _filter.startDate,
          endDate: _filter.endDate,
        );
    final disabledSorts = _isSearchMode
        ? disabledSearchSortsForDateFilter(
            isPremium: widget.isPremium,
            hasDateFilter: hasDateFilter,
          )
        : const <String>{};
    final dateValidationIssue = _isSearchMode && _showCustomDates
        ? validateSearchDateRange(_filter.startDate, _filter.endDate)
        : null;

    final minBmKey = _showCustomBookmarks
        ? 'custom'
        : (_filter.minBookmarks == null ? 'none' : '${_filter.minBookmarks}');
    final timeKey = _showCustomDates ? 'custom' : _filter.timeRange;

    final sortOptions = [
      ('popular_desc', ptiloL10n(context, '按热度', 'Popular'), null),
      ('date_desc', ptiloL10n(context, '最新', 'Newest'), null),
      ('date_asc', ptiloL10n(context, '最早', 'Oldest'), null),
      ('popular_male', ptiloL10n(context, '男性向', 'Male'), null),
      ('popular_female', ptiloL10n(context, '女性向', 'Female'), null),
      ('preview', ptiloL10n(context, '预览', 'Preview'), null),
    ];

    final activeTagLower = _filter.tag?.trim().toLowerCase();
    final leftCol = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (!_isSearchMode && widget.tagFacets.isNotEmpty)
          bentoCard(
            Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: Text(
                        ptiloL10n(context, '标签筛选', 'Tags'),
                        style: tt.labelLarge?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                    if (activeTagLower != null && activeTagLower.isNotEmpty)
                      TextButton(
                        style: TextButton.styleFrom(
                          visualDensity: VisualDensity.compact,
                          padding: const EdgeInsets.symmetric(horizontal: 8),
                        ),
                        onPressed: () =>
                            _update(_filter.copyWith(clearTag: true)),
                        child: Text(t.ptilo.artist_filter_all),
                      ),
                  ],
                ),
                const SizedBox(height: 8),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    VenireAnimatedPill(
                      key: const ValueKey('ptilo_collection_tag_filter_all'),
                      label: t.ptilo.artist_filter_all,
                      selected:
                          activeTagLower == null || activeTagLower.isEmpty,
                      onTap: () => _update(_filter.copyWith(clearTag: true)),
                    ),
                    for (final facet in widget.tagFacets.take(24))
                      VenireAnimatedPill(
                        key: ValueKey(
                          'ptilo_collection_tag_filter_${facet.name}',
                        ),
                        label:
                            facet.translatedName != null &&
                                facet.translatedName!.isNotEmpty
                            ? '#${facet.translatedName} (${facet.count})'
                            : '#${facet.name} (${facet.count})',
                        selected: activeTagLower == facet.name.toLowerCase(),
                        onTap: () {
                          final isSelected =
                              activeTagLower == facet.name.toLowerCase();
                          _update(
                            isSelected
                                ? _filter.copyWith(clearTag: true)
                                : _filter.copyWith(tag: facet.name),
                          );
                        },
                      ),
                  ],
                ),
              ],
            ),
          ),
        if (!widget.inlineDimensions.contains('sort'))
          bentoCard(
            _isSearchMode
                ? Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        ptiloL10n(context, '排序方式', 'Sort By'),
                        style: tt.labelLarge?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                      const SizedBox(height: 8),
                      tonalPillRow(
                        sortOptions,
                        _filter.sort,
                        (v) => _update(_filter.copyWith(sort: v)),
                        disabledValues: disabledSorts,
                        keyPrefix: 'ptilo_search_sort',
                        onDisabledTap: (v) {
                          VenireToast.show(
                            context,
                            searchDisabledSortToastMessage(tr, v),
                            tone: VenireTone.info,
                          );
                        },
                      ),
                      if (hasDateFilter) ...[
                        const SizedBox(height: 8),
                        Builder(
                          builder: (context) {
                            final hint = searchSortDialogHint(
                              tr,
                              isPremium: widget.isPremium,
                              autoSwitchedNoticeCode: _autoSwitchNoticeCode,
                            );
                            return VenireStatusBanner(
                              key: const ValueKey(
                                'ptilo_search_filter_date_preview_hint',
                              ),
                              animate: false,
                              tone: _autoSwitchNoticeCode != null
                                  ? VenireTone.warning
                                  : VenireTone.info,
                              icon: Icons.info_outline_rounded,
                              title: hint.title,
                              subtitle: hint.subtitle,
                            );
                          },
                        ),
                      ],
                    ],
                  )
                : PtiloMultiPrioritySortEditor(
                    rules: _filter.effectiveSortRules,
                    formulaWeights: _filter.formulaWeights,
                    onRulesChanged: (next) => _update(
                      _filter.copyWith(sortRules: next, sort: 'default'),
                    ),
                    onFormulaWeightsChanged: (w) =>
                        _update(_filter.copyWith(formulaWeights: w)),
                  ),
          ),
        bentoCard(
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Text(
                      ptiloL10n(context, 'users入り 热度门槛', 'users入り Threshold'),
                      style: tt.labelLarge?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  Text(
                    _isSearchMode
                        ? ptiloL10n(context, '非会员可用', 'Free Users OK')
                        : ptiloL10n(context, '本地即时计算', 'Instant Local'),
                    style: tt.labelSmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              tonalPillRow(
                [
                  ('none', ptiloL10n(context, '不限', 'Any'), null),
                  ('1000', '1k', null),
                  ('5000', '5k', null),
                  ('10000', '10k', null),
                  ('50000', '50k', null),
                  ('100000', '100k', null),
                ],
                _filter.usersThreshold,
                (v) => _update(_filter.copyWith(usersThreshold: v)),
              ),
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 10),
                child: VenireDivider(
                  height: 1,
                  color: scheme.outlineVariant.withValues(alpha: 0.4),
                ),
              ),
              Text(
                ptiloL10n(context, '收藏数区间', 'Bookmark Tier'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 8),
              tonalPillRow(
                [
                  ('none', ptiloL10n(context, '不限', 'Any'), null),
                  ('50', '50+', null),
                  ('100', '100+', null),
                  ('300', '300+', null),
                  ('1000', '1000+', null),
                  ('custom', ptiloL10n(context, '自定义', 'Custom'), null),
                ],
                minBmKey,
                (v) {
                  if (v == 'custom') {
                    setState(() => _showCustomBookmarks = true);
                    return;
                  }
                  _showCustomBookmarks = false;
                  _maxBmController.clear();
                  if (v == 'none') {
                    _minBmController.clear();
                    _update(
                      _filter.copyWith(
                        clearMinBookmarks: true,
                        clearMaxBookmarks: true,
                      ),
                    );
                  } else {
                    _minBmController.text = v;
                    _update(
                      _filter.copyWith(
                        minBookmarks: int.tryParse(v),
                        clearMaxBookmarks: true,
                      ),
                    );
                  }
                },
              ),
              if (_showCustomBookmarks) ...[
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        key: const ValueKey('ptilo_filter_min_bookmarks_input'),
                        controller: _minBmController,
                        keyboardType: TextInputType.number,
                        onChanged: (raw) {
                          final v = int.tryParse(raw.trim());
                          _update(
                            v == null || v <= 0
                                ? _filter.copyWith(clearMinBookmarks: true)
                                : _filter.copyWith(minBookmarks: v),
                          );
                        },
                        decoration: InputDecoration(
                          isDense: true,
                          labelText: ptiloL10n(context, '最低收藏', 'Min'),
                        ),
                      ),
                    ),
                    const Padding(
                      padding: EdgeInsets.symmetric(horizontal: 8),
                      child: Text('~'),
                    ),
                    Expanded(
                      child: TextField(
                        key: const ValueKey('ptilo_filter_max_bookmarks_input'),
                        controller: _maxBmController,
                        keyboardType: TextInputType.number,
                        onChanged: (raw) {
                          final v = int.tryParse(raw.trim());
                          _update(
                            v == null || v <= 0
                                ? _filter.copyWith(clearMaxBookmarks: true)
                                : _filter.copyWith(maxBookmarks: v),
                          );
                        },
                        decoration: InputDecoration(
                          isDense: true,
                          labelText: ptiloL10n(context, '最高收藏', 'Max'),
                        ),
                      ),
                    ),
                  ],
                ),
              ],
            ],
          ),
        ),
        if (!widget.inlineDimensions.contains('time'))
          bentoCard(
            Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: Text(
                        ptiloL10n(context, '投稿时间', 'Post Time'),
                        style: tt.labelLarge?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                    TextButton.icon(
                      key: const ValueKey('ptilo_filter_visual_range_btn'),
                      style: TextButton.styleFrom(
                        visualDensity: VisualDensity.compact,
                        padding: const EdgeInsets.symmetric(horizontal: 8),
                      ),
                      onPressed: _openExpressiveDateRange,
                      icon: const GlyphIcon(AppGlyphs.calendar, size: 15),
                      label: Text(ptiloL10n(context, '可视化选择', 'Visual Picker')),
                    ),
                  ],
                ),
                const SizedBox(height: 6),
                tonalPillRow(
                  [
                    ('all', ptiloL10n(context, '不限', 'Any'), null),
                    ('24h', '24h', null),
                    ('7d', ptiloL10n(context, '1周', '1W'), null),
                    ('1m', ptiloL10n(context, '1月', '1M'), null),
                    ('1y', ptiloL10n(context, '1年', '1Y'), null),
                    ('custom', ptiloL10n(context, '指定', 'Range'), null),
                  ],
                  timeKey,
                  (v) {
                    if (v == 'custom') {
                      setState(() => _showCustomDates = true);
                      _update(_filter.copyWith(timeRange: 'custom'));
                      return;
                    }
                    _showCustomDates = false;
                    _startDateController.clear();
                    _endDateController.clear();
                    _update(
                      _filter.copyWith(
                        timeRange: v,
                        clearStartDate: true,
                        clearEndDate: true,
                      ),
                    );
                  },
                  keyPrefix: 'ptilo_search_time',
                ),
                if (_showCustomDates) ...[
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      Expanded(
                        child: TextField(
                          key: const ValueKey('ptilo_filter_start_date_input'),
                          controller: _startDateController,
                          onChanged: (raw) {
                            final trimmed = raw.trim();
                            _update(
                              trimmed.isEmpty
                                  ? _filter.copyWith(clearStartDate: true)
                                  : _filter.copyWith(
                                      timeRange: 'custom',
                                      startDate: trimmed,
                                    ),
                            );
                          },
                          decoration: InputDecoration(
                            isDense: true,
                            labelText: ptiloL10n(context, '开始日期', 'Start'),
                            hintText: 'YYYY-MM-DD',
                            suffixIcon: IconButton(
                              icon: const GlyphIcon(
                                AppGlyphs.calendar,
                                size: 16,
                              ),
                              onPressed: () => _pickDate(isStart: true),
                            ),
                          ),
                        ),
                      ),
                      const Padding(
                        padding: EdgeInsets.symmetric(horizontal: 6),
                        child: Text('~'),
                      ),
                      Expanded(
                        child: TextField(
                          key: const ValueKey('ptilo_filter_end_date_input'),
                          controller: _endDateController,
                          onChanged: (raw) {
                            final trimmed = raw.trim();
                            _update(
                              trimmed.isEmpty
                                  ? _filter.copyWith(clearEndDate: true)
                                  : _filter.copyWith(
                                      timeRange: 'custom',
                                      endDate: trimmed,
                                    ),
                            );
                          },
                          decoration: InputDecoration(
                            isDense: true,
                            labelText: ptiloL10n(context, '结束日期', 'End'),
                            hintText: 'YYYY-MM-DD',
                            suffixIcon: IconButton(
                              icon: const GlyphIcon(
                                AppGlyphs.calendar,
                                size: 16,
                              ),
                              onPressed: () => _pickDate(isStart: false),
                            ),
                          ),
                        ),
                      ),
                    ],
                  ),
                ],
                if (dateValidationIssue != null) ...[
                  const SizedBox(height: 8),
                  VenireStatusBanner(
                    key: const ValueKey(
                      'ptilo_search_filter_date_validation_hint',
                    ),
                    animate: false,
                    tone: VenireTone.error,
                    icon: Icons.error_outline_rounded,
                    title: searchDateValidationMessage(tr, dateValidationIssue),
                  ),
                ],
              ],
            ),
          ),
      ],
    );

    final rightCol = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        bentoCard(
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                ptiloL10n(context, '画幅与清晰度', 'Ratio & Resolution'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 8),
              tonalPillRow(
                [
                  (
                    'landscape',
                    ptiloL10n(context, '横图', 'Wide'),
                    Icons.crop_landscape_rounded,
                  ),
                  (
                    'portrait',
                    ptiloL10n(context, '竖图', 'Tall'),
                    Icons.crop_portrait_rounded,
                  ),
                  (
                    'square',
                    ptiloL10n(context, '方形', 'Square'),
                    Icons.crop_square_rounded,
                  ),
                ],
                _filter.ratioPattern,
                (v) => _update(_filter.copyWith(ratioPattern: v)),
                toggleOffValue: 'all',
              ),
              const SizedBox(height: 8),
              tonalPillRow(
                const [
                  ('gt3000', '≥ 3000px', null),
                  ('1k_3k', '1k~3k', null),
                  ('le999', '≤ 999px', null),
                ],
                _filter.resolutionBucket,
                (v) => _update(_filter.copyWith(resolutionBucket: v)),
                toggleOffValue: 'all',
              ),
            ],
          ),
        ),
        bentoCard(
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                ptiloL10n(context, '作品类别', 'Artwork Type'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 8),
              tonalPillRow(
                [
                  if (!_isSearchMode)
                    ('all', ptiloL10n(context, '全部', 'All'), null),
                  (
                    'illust_ugoira',
                    ptiloL10n(context, '插画+动图', 'Illust+Gif'),
                    null,
                  ),
                  ('illust', ptiloL10n(context, '插画', 'Illust'), null),
                  ('ugoira', ptiloL10n(context, '动图', 'Ugoira'), null),
                  ('manga', ptiloL10n(context, '漫画', 'Manga'), null),
                  if (!_isSearchMode)
                    ('novel', ptiloL10n(context, '小说', 'Novel'), null),
                ],
                _filter.workType,
                (v) => _update(_filter.copyWith(workType: v)),
              ),
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 10),
                child: VenireDivider(
                  height: 1,
                  color: scheme.outlineVariant.withValues(alpha: 0.4),
                ),
              ),
              Text(
                ptiloL10n(context, '内容分级与 AI', 'Rating & AI'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 8),
              Row(
                children: [
                  for (final entry in [
                    (
                      'hide_ai',
                      ptiloL10n(context, '屏蔽 AI', 'Hide AI'),
                      true,
                      _filter.aiMode == 'hide_ai',
                    ),
                    (
                      'only_ai',
                      ptiloL10n(context, '仅看 AI', 'AI Only'),
                      true,
                      _filter.aiMode == 'only_ai',
                    ),
                    (
                      'safe',
                      ptiloL10n(context, '全年龄', 'Safe'),
                      false,
                      _filter.r18Mode == 'safe',
                    ),
                    (
                      'r18',
                      ptiloL10n(context, '仅 R-18', 'R-18'),
                      false,
                      _filter.r18Mode == 'r18',
                    ),
                  ]) ...[
                    if (entry.$1 != 'hide_ai') const SizedBox(width: 6),
                    Expanded(
                      child: InkWell(
                        borderRadius: BorderRadius.circular(12),
                        onTap: () {
                          if (entry.$3) {
                            _update(
                              _filter.copyWith(
                                aiMode: entry.$4 ? 'all' : entry.$1,
                              ),
                            );
                          } else {
                            _update(
                              _filter.copyWith(
                                r18Mode: entry.$4 ? 'all' : entry.$1,
                              ),
                            );
                          }
                        },
                        child: Container(
                          height: 36,
                          decoration: BoxDecoration(
                            color: entry.$4
                                ? scheme.primaryContainer
                                : scheme.surfaceContainerHigh,
                            borderRadius: BorderRadius.circular(12),
                          ),
                          alignment: Alignment.center,
                          child: Text(
                            entry.$2,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: tt.labelMedium?.copyWith(
                              fontWeight: entry.$4
                                  ? FontWeight.w800
                                  : FontWeight.w600,
                              color: entry.$4
                                  ? scheme.onPrimaryContainer
                                  : scheme.onSurface,
                            ),
                          ),
                        ),
                      ),
                    ),
                  ],
                ],
              ),
            ],
          ),
        ),
        VenireSettingsToggleList(
          toggles: [
            VenireSettingToggle(
              title: ptiloL10n(context, '过滤已收藏作品', 'Hide Bookmarked'),
              description: ptiloL10n(
                context,
                '隐藏已加入收藏夹的作品',
                'Hide works already in bookmarks',
              ),
              leading: VenireTonalIconBadge(
                active: _filter.hideBookmarked,
                child: GlyphIcon(
                  AppGlyphs.bookmark,
                  fill: _filter.hideBookmarked ? 1.0 : 0.0,
                  size: 18,
                  color: VenireTonalIconBadge.foregroundColorOf(
                    context,
                    active: _filter.hideBookmarked,
                  ),
                ),
              ),
              value: _filter.hideBookmarked,
              onChanged: (v) => _update(_filter.copyWith(hideBookmarked: v)),
            ),
            VenireSettingToggle(
              title: _isSearchMode
                  ? ptiloL10n(context, '屏蔽疑似违规作品', 'Filter by Mute Rules')
                  : ptiloL10n(context, '应用屏蔽规则', 'Filter by Mute Rules'),
              description: _isSearchMode
                  ? ptiloL10n(
                      context,
                      '由服务端剔除可能妨碍搜索的作品',
                      'Exclude works matching mute rules',
                    )
                  : ptiloL10n(
                      context,
                      '按已屏蔽标签、画师与作品过滤当前集合',
                      'Exclude muted tags, artists & works',
                    ),
              leading: VenireTonalIconBadge(
                active: _filter.applyMutes,
                child: GlyphIcon(
                  AppGlyphs.shield,
                  fill: _filter.applyMutes ? 1.0 : 0.0,
                  size: 18,
                  color: VenireTonalIconBadge.foregroundColorOf(
                    context,
                    active: _filter.applyMutes,
                  ),
                ),
              ),
              value: _filter.applyMutes,
              onChanged: (v) => _update(_filter.copyWith(applyMutes: v)),
            ),
          ],
        ),
        if (!_isSearchMode)
          bentoCard(
            PtiloReactionFilterSection(
              value: _filter.reactionFilter,
              onChanged: (rf) => _update(_filter.copyWith(reactionFilter: rf)),
            ),
          ),
      ],
    );

    final querySuffix = _filter.usersThreshold == 'none'
        ? ''
        : ' ${_filter.usersThreshold}users入り';

    return VenireExpressiveThemeBridge(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(20, 16, 20, 16),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(
                  child: Wrap(
                    spacing: 8,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    children: [
                      Text(
                        widget.title ??
                            (_isSearchMode
                                ? ptiloL10n(context, '搜索筛选', 'Search Filters')
                                : ptiloL10n(
                                    context,
                                    '集合筛选',
                                    'Collection Filters',
                                  )),
                        style: tt.titleLarge?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 3,
                        ),
                        decoration: BoxDecoration(
                          color: activeCount > 0
                              ? scheme.primaryContainer
                              : scheme.surfaceContainerHigh,
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          activeCount > 0
                              ? t.ptilo.activefiltercount_filters_on(
                                  ph1: activeCount,
                                )
                              : ptiloL10n(context, '未启用筛选', 'No Filters'),
                          style: tt.labelSmall?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                      if (widget.totalCount != null)
                        Text(
                          '共 ${widget.totalCount} 项',
                          style: tt.labelSmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                    ],
                  ),
                ),
                if (widget.isDesktopTwoCol)
                  M3EIconButton(
                    variant: M3EIconButtonVariant.tonal,
                    size: M3EIconButtonSize.sm,
                    shape: M3EIconButtonShapeVariant.round,
                    tooltip: t.ptilo.close,
                    onPressed: () => Navigator.of(context).pop(),
                    icon: const GlyphIcon(AppGlyphs.close, size: 18),
                  ),
              ],
            ),
            if (widget.subtitle != null && widget.subtitle!.isNotEmpty) ...[
              const SizedBox(height: 2),
              Text(
                widget.subtitle!,
                style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
            ],
            if (!_isSearchMode &&
                !widget.inlineDimensions.contains('query')) ...[
              const SizedBox(height: 10),
              TextField(
                key: const ValueKey('ptilo_collection_filter_query_input'),
                controller: _queryController,
                onChanged: (v) => _update(_filter.copyWith(query: v)),
                decoration: InputDecoration(
                  isDense: true,
                  filled: true,
                  fillColor: scheme.surfaceContainerHigh,
                  hintText: ptiloL10n(
                    context,
                    '集合内检索（支持标签、标题、排除 -tag、OR 组合）',
                    'Filter in collection (tag, title, -exclude, OR)',
                  ),
                  prefixIcon: const Padding(
                    padding: EdgeInsets.only(left: 12, right: 8),
                    child: GlyphIcon(AppGlyphs.search, size: 18),
                  ),
                  prefixIconConstraints: const BoxConstraints(
                    minWidth: 38,
                    minHeight: 38,
                  ),
                  border: OutlineInputBorder(
                    borderRadius: BorderRadius.circular(999),
                    borderSide: BorderSide.none,
                  ),
                  suffixIcon: _queryController.text.isEmpty
                      ? null
                      : Padding(
                          padding: const EdgeInsets.only(right: 4),
                          child: M3EIconButton(
                            variant: M3EIconButtonVariant.standard,
                            size: M3EIconButtonSize.xs,
                            shape: M3EIconButtonShapeVariant.round,
                            onPressed: () {
                              _queryController.clear();
                              _update(_filter.copyWith(query: ''));
                            },
                            icon: const GlyphIcon(AppGlyphs.close, size: 15),
                          ),
                        ),
                ),
              ),
            ],
            if (!widget.isDesktopTwoCol) ...[
              const SizedBox(height: 10),
              PtiloConnectedPillGroup<int>(
                keyPrefix: _isSearchMode ? 'sf_mobile_tab' : 'cf_mobile_tab',
                selectedValue: _mobileTab,
                onSelected: (v) => setState(() => _mobileTab = v),
                options: [
                  (
                    value: 0,
                    label: widget.inlineDimensions.contains('time')
                        ? siteStrings(context).byBookmarks
                        : ptiloL10n(context, '热度与时间', 'Popularity & Time'),
                    icon: Icons.local_fire_department_rounded,
                  ),
                  (
                    value: 1,
                    label: ptiloL10n(context, '画质与净化', 'Quality & Filter'),
                    icon: Icons.tune_rounded,
                  ),
                ],
              ),
            ],
            const SizedBox(height: 12),
            Flexible(
              child: SingleChildScrollView(
                child: widget.isDesktopTwoCol
                    ? Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Expanded(child: leftCol),
                          const SizedBox(width: 14),
                          Expanded(child: rightCol),
                        ],
                      )
                    : (_mobileTab == 0 ? leftCol : rightCol),
              ),
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                if (_isSearchMode)
                  Expanded(
                    child: Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 14,
                        vertical: 10,
                      ),
                      decoration: BoxDecoration(
                        color: scheme.surfaceContainerHigh,
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Text(
                        '${ptiloL10n(context, '最终检索词', 'Final Query')} · ${widget.searchQuery}$querySuffix',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: tt.labelMedium?.copyWith(
                          color: scheme.onSurface,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ),
                  )
                else ...[
                  M3EButton.text(
                    key: const ValueKey('ptilo_collection_filter_reset_btn'),
                    size: M3EButtonSize.sm,
                    onPressed: activeCount == 0 ? null : _resetAll,
                    child: Text(t.ptilo.reset),
                  ),
                  const Spacer(),
                ],
                if (_isSearchMode) const SizedBox(width: 10),
                M3EButton.tonal(
                  shape: M3EButtonShape.round,
                  size: M3EButtonSize.sm,
                  onPressed: () => Navigator.of(context).pop(),
                  child: Text(t.ptilo.close),
                ),
                const SizedBox(width: 8),
                M3EButton.filled(
                  key: _isSearchMode
                      ? const ValueKey('ptilo_search_filter_apply_btn')
                      : const ValueKey('ptilo_collection_filter_apply_btn'),
                  shape: M3EButtonShape.round,
                  size: M3EButtonSize.sm,
                  onPressed: _isSearchMode && dateValidationIssue != null
                      ? null
                      : () {
                          var applied = _filter;
                          if (_isSearchMode &&
                              applied.timeRange == 'custom' &&
                              (applied.startDate?.trim().isEmpty ?? true) &&
                              (applied.endDate?.trim().isEmpty ?? true)) {
                            applied = applied.copyWith(timeRange: 'all');
                            if (widget.searchStore != null) {
                              syncUnifiedFilterToSearchStore(
                                widget.searchStore!,
                                applied,
                              );
                            }
                          }
                          final appliedNotice =
                              _isSearchMode &&
                                  hasActiveSearchDateFilter(
                                    timeRange: applied.timeRange,
                                    startDate: applied.startDate,
                                    endDate: applied.endDate,
                                  )
                              ? _autoSwitchNoticeCode
                              : null;
                          widget.onAutoSwitchNotice?.call(appliedNotice);
                          Navigator.of(context).pop();
                          widget.onApply(applied);
                        },
                  child: Text(
                    _isSearchMode
                        ? ptiloL10n(context, '应用并搜索', 'Apply & Search')
                        : ptiloL10n(context, '应用筛选', 'Apply Filters'),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
