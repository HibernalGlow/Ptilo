import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_side_detail/venire_side_detail.dart';

import 'translation/ptilo_detail_translation_scope.dart';
import 'ptilo_detail_tabs_l10n.dart';

import 'package:ptilo_flutter/core/ptilo_retained_surface.dart';
import 'package:ptilo_flutter/features/detail/ptilo_danmaku_overlay.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_comments_pane.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_dictionary_helper.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_illust_modes.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_settings_sheet.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_novel_inspector.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_more_menu.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';
import 'package:ptilo_flutter/features/detail/ptilo_manga_series_workspace_host.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_dialogs.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_series_workspace_host.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_collection.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_novel_body_loader.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

class PtiloLiveDetailHost extends StatefulWidget {
  const PtiloLiveDetailHost({
    super.key,
    required this.artwork,
    required this.controller,
    required this.isPhone,
    required this.initialPage,
    required this.background,
    required this.onClose,
    this.onPinToBubble,
    required this.onOpenArtwork,
    required this.onOpenTagSearch,
    this.onSearchTagFromMenu,
    this.onHandoffToRossi,
    this.onHandoffWorks,
    required this.onHandoffNovel,
    this.settingsStore,
    this.detailContextId = PtiloDetailContextIds.other,
    this.predictiveBackEnabled,
    this.predictiveBackAnimated = true,
    this.availableWidth,
    this.detailTabs = const <VenireSideDetailTab>[],
    this.detailTabLeading,
    this.detailStripKey,
    this.activeDetailTabId,
    this.onSelectDetailTab,
    this.onCloseDetailTab,
    this.onCloseOtherDetailTabs,
    this.onCloseDetailTabsToRight,
    this.onReorderDetailTabs,
    this.onCloseAllDetailTabs,
    this.onActivePageChanged,
    this.onSwitchPreviousArtwork,
    this.onSwitchNextArtwork,
    this.mediaPageBuilder,
  });

  /// 非空时由宿主自身挂载预测性返回：非停靠形态只缩放详情层，
  /// [background] 作为真实目的地留在缩放层之下（不再出现黑底）。
  /// 为 null 时保持旧行为（由外层自行包裹）。
  final bool? predictiveBackEnabled;
  final bool predictiveBackAnimated;

  /// 外层已通过统一 `LayoutBuilder` 测得可用宽度时直接透传，
  /// 避免在宿主内再嵌套 `LayoutBuilder` 导致 `background` 的 `GlobalKey` 跨布局构建边界迁移。
  final double? availableWidth;

  final PtiloArtworkItem artwork;
  final PtiloWorkspaceController controller;
  final bool isPhone;
  final int initialPage;
  final Widget background;
  final VoidCallback onClose;
  final VoidCallback? onPinToBubble;
  final void Function(PtiloArtworkItem art, {int page}) onOpenArtwork;
  final ValueChanged<String> onOpenTagSearch;
  final ValueChanged<String>? onSearchTagFromMenu;
  final void Function(PtiloArtworkItem art, {int page})? onHandoffToRossi;
  final ValueChanged<PtiloReaderWorks>? onHandoffWorks;
  final Future<void> Function({
    required String novelId,
    required String title,
    required String contentText,
    String? authorName,
    String? seriesId,
    String? seriesTitle,
  })
  onHandoffNovel;
  final PtiloSettingsStore? settingsStore;
  final String detailContextId;
  final List<VenireSideDetailTab> detailTabs;
  final Widget? detailTabLeading;
  final Key? detailStripKey;
  final String? activeDetailTabId;
  final ValueChanged<String>? onSelectDetailTab;
  final ValueChanged<String>? onCloseDetailTab;
  final ValueChanged<String>? onCloseOtherDetailTabs;
  final ValueChanged<String>? onCloseDetailTabsToRight;
  final ReorderCallback? onReorderDetailTabs;
  final VoidCallback? onCloseAllDetailTabs;
  final ValueChanged<int>? onActivePageChanged;
  final VoidCallback? onSwitchPreviousArtwork;
  final VoidCallback? onSwitchNextArtwork;
  final Widget? Function(BuildContext context, int pageIndex)? mediaPageBuilder;

  @override
  State<PtiloLiveDetailHost> createState() => _PtiloLiveDetailHostState();
}

class _PtiloLiveDetailHostState extends State<PtiloLiveDetailHost> {
  // The presentation chrome can move an unchanged inspector between layouts.
  final _inspectorKey = GlobalKey();
  bool _visitedFullComments = false;
  final TextEditingController _commentController = TextEditingController();

  late PtiloDetailPresentationStyle _presentationStyle;
  PtiloDetailSidebarSide _sidebarSide = PtiloDetailSidebarSide.right;
  bool _sidebarPinned = true;
  double _sidebarWidth = 420;
  bool _autoAdaptForNarrowWidth = true;
  PtiloDetailPresentationStyle _narrowWidthFallbackStyle =
      PtiloDetailPresentationStyle.floatingCenter;
  bool _showFullComments = false;
  late PtiloDetailTabsMode _tabsMode;
  late PtiloDetailTabsStyle _tabsStyle;
  late double _tabsMaxWidth;
  late int _activePage;
  int _artworkTransitionDirection = 1;
  int? _pendingSwitchDirection;
  final PtiloDetailDictionaryCache _dictCache = PtiloDetailDictionaryCache();

  void _onDictChanged() {
    if (mounted) setState(() {});
  }

  void _triggerSwitchPrevious() {
    _pendingSwitchDirection = -1;
    widget.onSwitchPreviousArtwork?.call();
  }

  void _triggerSwitchNext() {
    _pendingSwitchDirection = 1;
    widget.onSwitchNextArtwork?.call();
  }

  int _resolveTransitionDirection(PtiloLiveDetailHost oldWidget) {
    final pending = _pendingSwitchDirection;
    _pendingSwitchDirection = null;
    if (pending != null) return pending;
    final oldId =
        oldWidget.activeDetailTabId ??
        '${oldWidget.artwork.sourceId}:${oldWidget.artwork.id}';
    final newId =
        widget.activeDetailTabId ??
        '${widget.artwork.sourceId}:${widget.artwork.id}';
    final tabs = widget.detailTabs.isNotEmpty
        ? widget.detailTabs
        : oldWidget.detailTabs;
    final oldIdx = tabs.indexWhere((t) => t.id == oldId);
    final newIdx = tabs.indexWhere((t) => t.id == newId);
    if (oldIdx >= 0 && newIdx >= 0 && oldIdx != newIdx) {
      return newIdx > oldIdx ? 1 : -1;
    }
    return 1;
  }

  PtiloDetailZoneConfig get _resolvedZoneConfig =>
      loadPtiloDetailCustomization(widget.settingsStore)
          .resolveForContext(widget.detailContextId);

  void _syncPresentationFromStore({bool notify = false}) {
    final cfg = _resolvedZoneConfig;
    final nextStyle = widget.isPhone
        ? (cfg.presentationStyle == PtiloDetailPresentationStyle.domeSheet
              ? PtiloDetailPresentationStyle.domeSheet
              : PtiloDetailPresentationStyle.floatingCenter)
        : cfg.presentationStyle;
    final nextSide = cfg.sidebarSide;
    final nextPinned = cfg.sidebarPinned;
    final nextWidth = cfg.sidebarWidth.clamp(280.0, 820.0);
    final nextAutoAdapt = cfg.autoAdaptForNarrowWidth;
    final nextFallbackStyle = cfg.narrowWidthFallbackStyle;
    if (!notify) {
      _tabsMode = cfg.tabsMode;
      _tabsStyle = cfg.tabsStyle;
      _tabsMaxWidth = cfg.effectiveTabsMaxWidth;
      _presentationStyle = nextStyle;
      _sidebarSide = nextSide;
      _sidebarPinned = nextPinned;
      _sidebarWidth = nextWidth;
      _autoAdaptForNarrowWidth = nextAutoAdapt;
      _narrowWidthFallbackStyle = nextFallbackStyle;
      return;
    }
    if (_tabsMode != cfg.tabsMode ||
        _tabsStyle != cfg.tabsStyle ||
        (_tabsMaxWidth - cfg.effectiveTabsMaxWidth).abs() >= 1.0 ||
        nextStyle != _presentationStyle ||
        nextSide != _sidebarSide ||
        nextPinned != _sidebarPinned ||
        (nextWidth - _sidebarWidth).abs() >= 1.0 ||
        nextAutoAdapt != _autoAdaptForNarrowWidth ||
        nextFallbackStyle != _narrowWidthFallbackStyle) {
      setState(() {
        _tabsMode = cfg.tabsMode;
        _tabsStyle = cfg.tabsStyle;
        _tabsMaxWidth = cfg.effectiveTabsMaxWidth;
        _presentationStyle = nextStyle;
        _sidebarSide = nextSide;
        _sidebarPinned = nextPinned;
        _sidebarWidth = nextWidth;
        _autoAdaptForNarrowWidth = nextAutoAdapt;
        _narrowWidthFallbackStyle = nextFallbackStyle;
      });
    }
  }

  void _onSettingsChanged() {
    if (!mounted) return;
    _syncPresentationFromStore(notify: true);
  }

  @override
  void initState() {
    super.initState();
    _activePage = widget.initialPage;
    _syncPresentationFromStore();
    widget.settingsStore?.addListener(_onSettingsChanged);
    _dictCache.addListener(_onDictChanged);
    _loadDetail();
  }

  @override
  void didUpdateWidget(covariant PtiloLiveDetailHost oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.settingsStore != widget.settingsStore) {
      oldWidget.settingsStore?.removeListener(_onSettingsChanged);
      widget.settingsStore?.addListener(_onSettingsChanged);
      _syncPresentationFromStore();
    } else if (oldWidget.detailContextId != widget.detailContextId) {
      _syncPresentationFromStore();
    }
    if (oldWidget.artwork.id != widget.artwork.id ||
        oldWidget.artwork.sourceId != widget.artwork.sourceId) {
      _artworkTransitionDirection = _resolveTransitionDirection(oldWidget);
      _showFullComments = false;
      _visitedFullComments = false;
      _activePage = widget.initialPage;
      _commentController.clear();
      _loadDetail();
    }
    if (oldWidget.isPhone != widget.isPhone && widget.isPhone) {
      if (_presentationStyle == PtiloDetailPresentationStyle.sidePanel) {
        _presentationStyle = PtiloDetailPresentationStyle.floatingCenter;
      }
    }
  }

  void _loadDetail() {
    final artwork = widget.artwork;
    final controller = widget.controller;
    if (artwork.sourceId != 'telegram' && artwork.sourceId != 'x') {
      controller.loadArtworkDetailExtras(artwork);
    }
    _dictCache.syncForArtwork(client: controller.client, artwork: artwork);
    // Recording notifies QuickReview listeners; defer it past the current
    // build so initState/didUpdateWidget never mark ancestors dirty mid-build.
    final page = _activePage;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted ||
          widget.artwork.id != artwork.id ||
          widget.artwork.sourceId != artwork.sourceId) {
        return;
      }
      controller.recordArtworkPageSeen(artwork, page);
    });
    if (artwork.mediaType == PtiloMediaLens.novel) {
      prefetchPtiloNovelBody(controller, artwork.id);
    } else if (artwork.sourceId == 'pixiv' &&
        !controller.artistIllustsCache.containsKey(artwork.artistId)) {
      controller.loadArtistWorkspace(artwork.artistId);
    }
  }

  @override
  void dispose() {
    widget.settingsStore?.removeListener(_onSettingsChanged);
    _dictCache
      ..removeListener(_onDictChanged)
      ..dispose();
    _commentController.dispose();
    super.dispose();
  }

  PtiloDetailPlacement _effectivePlacementForWidth(double availableWidth) =>
      resolvePtiloDetailPlacement(
        presentationStyle: _presentationStyle,
        sidebarSide: _sidebarSide,
        sidebarPinned: _sidebarPinned,
        autoAdaptForNarrowWidth: _autoAdaptForNarrowWidth,
        narrowWidthFallbackStyle: _narrowWidthFallbackStyle,
        availableWidth: availableWidth,
        sidebarWidth: _sidebarWidth,
        isPhone: widget.isPhone,
      );

  void _handleChangeStyle(
    PtiloDetailPresentationStyle style,
    PtiloDetailSidebarSide side,
  ) {
    setState(() {
      _presentationStyle = style;
      _sidebarSide = side;
    });
    final store = widget.settingsStore;
    if (store != null) {
      final current = loadPtiloDetailCustomization(store);
      final next = current.updateEffectiveForContext(
        widget.detailContextId,
        (c) => c.copyWith(presentationStyle: style, sidebarSide: side),
      );
      savePtiloDetailCustomization(store, next);
    }
  }

  void _handleTogglePinned() {
    final nextPinned = !_sidebarPinned;
    setState(() => _sidebarPinned = nextPinned);
    final store = widget.settingsStore;
    if (store != null) {
      final current = loadPtiloDetailCustomization(store);
      final next = current.updateEffectiveForContext(
        widget.detailContextId,
        (c) => c.copyWith(sidebarPinned: nextPinned),
      );
      savePtiloDetailCustomization(store, next);
    }
  }

  void _openCustomizeSheet(BuildContext context) {
    final store = widget.settingsStore;
    if (store == null) return;
    showPtiloDetailLiveSettingsSheet(
      context,
      controller: widget.controller,
      settingsStore: store,
      contextId: widget.detailContextId,
      presentationStyle: _presentationStyle,
      sidebarSide: _sidebarSide,
      onChangeStyle: _handleChangeStyle,
    );
  }

  List<VenireMoreMenuItem> _buildMoreMenuItems(BuildContext context) {
    final store = widget.settingsStore;
    return [
      if (store != null)
        VenireMoreMenuItem(
          key: const ValueKey('detail_more_open_live_settings'),
          icon: Icons.dock_rounded,
          label: '自定义详情页与工具区',
          detail: PtiloDetailContextIds.labelOf(widget.detailContextId),
          onPressed: () => _openCustomizeSheet(context),
        ),
      if (widget.onHandoffToRossi != null &&
          widget.artwork.mediaType != PtiloMediaLens.novel)
        VenireMoreMenuItem(
          icon: Icons.menu_book_rounded,
          label: t
              .ptilo
              .hand_off_to_the_rossi_reader_for_lossless_full_screen_viewing,
          onPressed: () => _handleMoreAction('handoff_rossi'),
        ),
      if (widget.onHandoffWorks != null &&
          widget
                  .controller
                  .relatedCache[widget.artwork.detailCacheKey]
                  ?.isNotEmpty ==
              true)
        VenireMoreMenuItem(
          icon: Icons.collections_bookmark_outlined,
          label: context.t.ptilo.reader_handoff_related,
          onPressed: () => widget.onHandoffWorks!(
            PtiloReaderWorks(
              title: context.t.ptilo.detail_related,
              items: widget
                  .controller
                  .relatedCache[widget.artwork.detailCacheKey]!,
              cursor: widget
                  .controller
                  .relatedNextCursorCache[widget.artwork.detailCacheKey],
              loadPage: widget.controller.captureReaderRelatedPages(
                widget.artwork,
              ),
            ),
          ),
        ),
      VenireMoreMenuItem(
        icon: Icons.subtitles_rounded,
        label: context.t.ptilo.detail_danmaku,
        onPressed: () => _handleMoreAction('danmaku_control'),
      ),
      VenireMoreMenuItem(
        icon: Icons.compare_rounded,
        label: context.t.ptilo.detail_ai_compare,
        onPressed: () => _handleMoreAction('ai_compare'),
      ),
      VenireMoreMenuItem(
        icon: Icons.image_search_rounded,
        label: context.t.ptilo.detail_reverse_search,
        onPressed: () => _handleMoreAction('reverse_search'),
      ),
      VenireMoreMenuItem(
        key: const ValueKey('ptilo_detail_more_organize_bookmark'),
        icon: Icons.auto_fix_high_rounded,
        label: context.t.ptilo.bookmark_org_menu_entry,
        onPressed: () => _handleMoreAction('organize_bookmark'),
      ),
      VenireMoreMenuItem(
        icon: Icons.close_rounded,
        label: context.t.ptilo.detail_close,
        dividerBefore: true,
        onPressed: () => _handleMoreAction('close_detail'),
      ),
    ];
  }

  void _handleMoreAction(String action) {
    final c = widget.controller;
    final art = widget.artwork;
    final detail = c.detailCache[art.detailCacheKey];
    final pageUrls = (detail != null && detail.pageUrls.isNotEmpty)
        ? detail.pageUrls
        : art.resolvedMediaUrls;
    switch (action) {
      case 'handoff_rossi':
        widget.onHandoffToRossi?.call(art, page: _activePage);
      case 'danmaku_control':
        showPtiloDanmakuControlSheet(context, c);
      case 'close_detail':
        widget.onClose();
      default:
        ptiloDispatchDetailMoreDialogAction(
          context,
          action: action,
          controller: c,
          artwork: art,
          pageUrls: pageUrls,
          activePage: _activePage,
          onOpenArtwork: widget.onOpenArtwork,
        );
    }
  }

  void _openCommentUser(int userId, String userName) {
    if (userId <= 0) return;
    widget.onClose();
    widget.controller.openArtistBubble('artist:$userId', userName);
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    final art = c.detailedArtwork(widget.artwork);
    final comments =
        c.commentsCache[art.detailCacheKey] ?? const <PtiloIllustComment>[];
    final localComments = c.customCommentsByWorkId[art.id] ?? const <String>[];
    final isNovel = art.mediaType == PtiloMediaLens.novel;
    final detail = isNovel ? null : c.detailCache[art.detailCacheKey];
    final extras = isNovel ? null : c.externalExtrasCache[art.detailCacheKey];
    final caption = ptiloDetailPlainCaption(
      extras?.cleanedCaption ?? detail?.caption ?? art.caption,
    );
    final nativeTagTranslations = {
      for (final tag in detail?.summary.tagDetails ?? const <PtiloWorkTag>[])
        if (tag.translatedName?.trim().isNotEmpty == true)
          tag.name: tag.translatedName!,
    };
    final tagTranslations = _dictCache.mergeWithNative(nativeTagTranslations);
    final tagOrigins = <String, PtiloTagTranslationOrigin>{
      for (final tag in nativeTagTranslations.keys)
        tag: const PtiloTagTranslationOrigin.official(),
      for (final entry in _dictCache.origins.entries)
        entry.key: PtiloTagTranslationOrigin.dictionary(entry.value),
    };
    final Widget detailPane;
    final strip = _buildTabStrip(context);
    final mode =
        (isNovel || _showFullComments) && _tabsMode != PtiloDetailTabsMode.hover
        ? PtiloDetailTabsMode.inline
        : _tabsMode;
    if (isNovel) {
      final normId = normalizePtiloNovelId(art.id);
      final cachedRead = c.novelReadCache[art.id] ?? c.novelReadCache[normId];
      final resolvedSeriesTitle =
          (art.seriesTitle ?? cachedRead?.seriesTitle ?? '').trim();
      final resolvedSeriesId = cachedRead?.seriesId?.toString();
      final store = widget.settingsStore;
      detailPane = PtiloNovelInspectorPane(
        novel: art,
        controller: c,
        settingsStore: store,
        detailContextId: widget.detailContextId,
        presentationStyle: _presentationStyle,
        sidebarSide: _sidebarSide,
        sidebarPinned: _sidebarPinned,
        isPhone: widget.isPhone,
        onChangeStyle: _handleChangeStyle,
        onTogglePinned: _handleTogglePinned,
        onStartReading: () => widget.onHandoffNovel(
          novelId: art.id,
          title: art.title,
          contentText: art.caption.isNotEmpty ? art.caption : art.title,
          authorName: art.artistName,
          seriesId: resolvedSeriesId,
          seriesTitle: resolvedSeriesTitle.isNotEmpty
              ? resolvedSeriesTitle
              : art.seriesTitle,
        ),
        onOpenArtist: () {
          c.openArtistBubble(art.artistId, art.artistName);
        },
        onOpenSeries: resolvedSeriesTitle.isEmpty
            ? null
            : () => showPtiloNovelSeriesWorkspaceSheet(
                context,
                controller: c,
                seriesTitle: resolvedSeriesTitle,
                seriesId: resolvedSeriesId,
                artistId: art.artistId,
                authorName: art.artistName,
                coverUrl: art.previewUrl,
                currentNovelId: art.id,
                initialChapters: [
                  PtiloNovelSeriesChapter(
                    novelId: art.id,
                    title: art.title,
                    authorName: art.artistName,
                    text: cachedRead?.text ?? '',
                    textLength: cachedRead?.text.length ?? 0,
                    seriesTitle: resolvedSeriesTitle,
                    coverUrl: art.previewUrl,
                  ),
                ],
                onOpenArtist: () {
                  c.openArtistBubble(art.artistId, art.artistName);
                },
                onOpenChapter: (ch) => widget.onHandoffNovel(
                  novelId: ch.novelId,
                  title: ch.title,
                  contentText: ch.text,
                  authorName: ch.authorName.isNotEmpty
                      ? ch.authorName
                      : art.artistName,
                  seriesId: resolvedSeriesId,
                  seriesTitle: ch.seriesTitle ?? resolvedSeriesTitle,
                ),
              ),
        onToggleFollow: () => c.toggleFollowArtist(art.artistId),
        onOpenFullComments: () => setState(() {
          _visitedFullComments = true;
          _showFullComments = true;
        }),
        onOpenCommentUser: art.sourceId == 'pixiv' ? _openCommentUser : null,
        onTapTag: widget.onOpenTagSearch,
        onToggleBookmark: () => c.toggleBookmark(art),
        onPinToBubble: widget.onPinToBubble,
        onCustomizeToolbar: store == null
            ? null
            : () => _openCustomizeSheet(context),
        moreContextMenuBuilder: (_) => buildPtiloDetailMoreMenuSpec(
          context: context,
          toolbarConfig: _resolvedZoneConfig,
          detailContextId: widget.detailContextId,
          presentationStyle: _presentationStyle,
          sidebarSide: _sidebarSide,
          sidebarPinned: _sidebarPinned,
          danmakuEnabled: false,
          isNovel: true,
          hasRelatedWorks: false,
          settingsStore: store,
          onTogglePinned: _handleTogglePinned,
          onPinToBubble: widget.onPinToBubble,
          onChangeStyle: _handleChangeStyle,
          onOpenCustomizeToolbar: store == null
              ? null
              : () => _openCustomizeSheet(context),
          onOpenBookmarkOrganize: () => _handleMoreAction('organize_bookmark'),
          onClose: widget.onClose,
        ),
        onClose: widget.onClose,
        textLength: cachedRead != null && cachedRead.text.isNotEmpty
            ? cachedRead.text.length
            : 12400,
        comments: comments,
      );
    } else {
      final resolvedIllustSeriesTitle =
          (art.seriesTitle ?? detail?.summary.seriesTitle ?? '').trim();
      final resolvedIllustSeriesId = detail?.summary.seriesId?.toString();
      final store = widget.settingsStore;
      final danmaku = store == null
          ? const PtiloDanmakuConfig()
          : PtiloDanmakuConfig.fromStore(store);
      final danmakuOn = danmaku.enabled && danmaku.showInDetail;
      detailPane = PtiloIllustInspectorPane(
        belowImageTabs: mode == PtiloDetailTabsMode.belowImage ? strip : null,
        moduleTabs: mode == PtiloDetailTabsMode.module ? strip : null,
        artwork: art,
        controller: c,
        settingsStore: store,
        mediaPageBuilder: widget.mediaPageBuilder,
        detailContextId: widget.detailContextId,
        presentationStyle: _presentationStyle,
        sidebarSide: _sidebarSide,
        sidebarPinned: _sidebarPinned,
        danmakuEnabled: danmakuOn,
        isPhone: widget.isPhone,
        initialPage: _activePage,
        transitionDirection: _artworkTransitionDirection,
        onSwitchPreviousArtwork: widget.onSwitchPreviousArtwork == null
            ? null
            : _triggerSwitchPrevious,
        onSwitchNextArtwork: widget.onSwitchNextArtwork == null
            ? null
            : _triggerSwitchNext,
        onPageChanged: (page) {
          _activePage = page;
          widget.onActivePageChanged?.call(page);
          c.recordArtworkPageSeen(
            art,
            page,
            totalPages: detail?.pageUrls.length ?? art.pageCount,
          );
        },
        onChangeStyle: _handleChangeStyle,
        onTogglePinned: _handleTogglePinned,
        onPinToBubble: widget.onPinToBubble,
        onToggleDanmaku: store == null
            ? null
            : () => store.setValues({
                'danmaku.enabled': !danmakuOn,
                if (!danmakuOn) 'danmaku.showInDetail': true,
              }),
        onCustomizeToolbar: store == null
            ? null
            : () => _openCustomizeSheet(context),
        onClose: widget.onClose,
        onOpenArtwork: (item) => widget.onOpenArtwork(item),
        onOpenArtist: () {
          c.openArtistBubble(art.artistId, art.artistName);
        },
        onOpenSeries: resolvedIllustSeriesTitle.isEmpty
            ? null
            : () => showPtiloMangaSeriesWorkspaceSheet(
                context,
                controller: c,
                seriesTitle: resolvedIllustSeriesTitle,
                seriesId: resolvedIllustSeriesId,
                artistId: art.artistId,
                authorName: art.artistName,
                coverUrl: art.previewUrl,
                currentArtworkId: art.id,
                initialWorks: [art],
                onOpenArtwork: (item) => widget.onOpenArtwork(item),
                onOpenReader: widget.onHandoffToRossi,
                onHandoffWorks: widget.onHandoffWorks,
                onOpenArtist: () {
                  c.openArtistBubble(art.artistId, art.artistName);
                },
              ),
        onOpenTagSearch: widget.onOpenTagSearch,
        onSearchTagFromMenu: widget.onSearchTagFromMenu,
        onOpenReader: (page) => widget.onHandoffToRossi?.call(art, page: page),
        onOpenFullComments: () => setState(() {
          _visitedFullComments = true;
          _showFullComments = true;
        }),
        onOpenCommentUser: art.sourceId == 'pixiv' ? _openCommentUser : null,
        // The popup route lives above the Ptilo translations provider.
        moreMenuItemsBuilder: (_) => _buildMoreMenuItems(context),
        moreContextMenuBuilder: (_) => buildPtiloDetailMoreMenuSpec(
          context: context,
          toolbarConfig: _resolvedZoneConfig,
          detailContextId: widget.detailContextId,
          presentationStyle: _presentationStyle,
          sidebarSide: _sidebarSide,
          sidebarPinned: _sidebarPinned,
          danmakuEnabled: danmakuOn,
          isNovel: isNovel,
          hasRelatedWorks:
              widget
                  .controller
                  .relatedCache[widget.artwork.detailCacheKey]
                  ?.isNotEmpty ==
              true,
          settingsStore: store,
          onTogglePinned: _handleTogglePinned,
          onPinToBubble: widget.onPinToBubble,
          onChangeStyle: _handleChangeStyle,
          onToggleDanmaku: store == null
              ? null
              : () => store.setValues({
                  'danmaku.enabled': !danmakuOn,
                  if (!danmakuOn) 'danmaku.showInDetail': true,
                }),
          onOpenCustomizeToolbar: store == null
              ? null
              : () => _openCustomizeSheet(context),
          onHandoffToRossi: widget.onHandoffToRossi == null
              ? null
              : () => _handleMoreAction('handoff_rossi'),
          onHandoffRelated: widget.onHandoffWorks == null
              ? null
              : () => widget.onHandoffWorks!(
                  PtiloReaderWorks(
                    title: context.t.ptilo.detail_related,
                    items: widget
                        .controller
                        .relatedCache[widget.artwork.detailCacheKey]!,
                    cursor: widget
                        .controller
                        .relatedNextCursorCache[widget.artwork.detailCacheKey],
                    loadPage: widget.controller.captureReaderRelatedPages(
                      widget.artwork,
                    ),
                  ),
                ),
          onOpenDanmakuControl: () => _handleMoreAction('danmaku_control'),
          onOpenAiCompare: () => _handleMoreAction('ai_compare'),
          onOpenReverseSearch: () => _handleMoreAction('reverse_search'),
          onOpenBookmarkOrganize: () => _handleMoreAction('organize_bookmark'),
          onClose: widget.onClose,
        ),
      );
    }

    return PtiloDetailDictionaryScope(
      onInspectTag: (rawTag) => openPtiloDetailTagMeaningSheet(
        context,
        client: c.client,
        artwork: art,
        rawTag: rawTag,
        settingsStore: widget.settingsStore,
        cache: _dictCache,
      ),
      child: PtiloDetailTranslationScope(
        workKey: (art.sourceId, art.mediaType, art.id),
        client: c.client,
        settingsStore: widget.settingsStore,
        target:
            widget.settingsStore?.stringValue(
              'novelReader.translateTargetLang',
              'zh-CN',
            ) ??
            'zh-CN',
        bilingual:
            widget.settingsStore?.stringValue(
              'novelReader.translateDisplayStyle',
              'REPLACE',
            ) ==
            'BILINGUAL',
        tagTranslations: tagTranslations,
        tagOrigins: tagOrigins,
        tagCategories: _dictCache.categories,
        texts: [
          art.title,
          art.artistName.trim(),
          caption,
          for (final tag in art.tags)
            if (!tagTranslations.containsKey(tag)) tag,
          for (final comment in comments) ...[
            comment.userName,
            comment.comment,
          ],
        ],
        child: Builder(
          builder: (context) {
            Widget buildForWidth(double width) {
              final placement = _effectivePlacementForWidth(width);
              final hostWrapsPredictiveBack =
                  widget.predictiveBackEnabled != null;
              // 停靠形态下列表与详情在 Row 中并排，整体缩放即可；只有非停靠形态需要把
              // 真实列表移到缩放层之下作为目的地预览。
              final hostOwnsPredictiveBack =
                  hostWrapsPredictiveBack && !placement.isDocked;
              final overlayCore = PtiloDetailOverlayHost(
                placement: placement,
                isPhone: widget.isPhone,
                sidebarWidth: _sidebarWidth,
                availableWidth: width,
                onResizeSidebarDelta: (delta) => setState(
                  () => _sidebarWidth = (_sidebarWidth + delta).clamp(
                    280.0,
                    820.0,
                  ),
                ),
                onResizeSidebarEnd: () {
                  final store = widget.settingsStore;
                  if (store == null) return;
                  final current = loadPtiloDetailCustomization(store);
                  final next = current.updateEffectiveForContext(
                    widget.detailContextId,
                    (c) => c.copyWith(sidebarWidth: _sidebarWidth),
                  );
                  savePtiloDetailCustomization(store, next);
                },
                onClose: widget.onClose,
                // 宿主接管预测性返回时，真实列表由外层容器绘制在缩放层之下，这里不再重复挂载。
                background: hostOwnsPredictiveBack
                    ? const SizedBox.expand()
                    : widget.background,
                detail: KeyedSubtree(
                  key: _inspectorKey,
                  child: _wrapDetailWithMultiTabs(
                    context,
                    strip: strip,
                    mode: mode,
                    placement: placement,
                    body: Stack(
                      fit: StackFit.expand,
                      children: [
                        PtiloRetainedSurface(
                          visible: !_showFullComments,
                          child: detailPane,
                        ),
                        if (_visitedFullComments)
                          PtiloRetainedSurface(
                            visible: _showFullComments,
                            child: Material(
                              color: Theme.of(context)
                                  .colorScheme
                                  .surfaceContainerLow,
                              child: Padding(
                                padding: const EdgeInsets.all(14),
                                child: PtiloDetailFullCommentsPane(
                                  comments: comments,
                                  localComments: localComments,
                                  commentController: _commentController,
                                  client: c.client,
                                  onOpenUser: art.sourceId == 'pixiv'
                                      ? _openCommentUser
                                      : null,
                                  onBack: () =>
                                      setState(() => _showFullComments = false),
                                  onSendComment: () {
                                    final text = _commentController.text.trim();
                                    if (text.isEmpty) return;
                                    c.addComment(art.id, text);
                                    _commentController.clear();
                                  },
                                ),
                              ),
                            ),
                          ),
                      ],
                    ),
                  ),
                ),
              );
              return hostWrapsPredictiveBack
                  ? VenirePredictiveBackContainer(
                      enabled: widget.predictiveBackEnabled!,
                      predictiveEnabled: widget.predictiveBackAnimated,
                      showDestinationScrim: !hostOwnsPredictiveBack,
                      onBack: widget.onClose,
                      background: hostOwnsPredictiveBack
                          ? widget.background
                          : null,
                      child: overlayCore,
                    )
                  : overlayCore;
            }

            final providedWidth = widget.availableWidth;
            if (providedWidth != null) {
              return buildForWidth(providedWidth);
            }
            return LayoutBuilder(
              builder: (context, constraints) =>
                  buildForWidth(constraints.maxWidth),
            );
          },
        ),
      ),
    );
  }

  List<VenireSideDetailTabMenuAction> _detailTabMenuActions(
    BuildContext context, {
    required VenireSideDetailTab tab,
    required int index,
  }) => ptiloBuildDetailTabMenuActions(
    context,
    tab: tab,
    index: index,
    total: widget.detailTabs.length,
    close: widget.onCloseDetailTab,
    closeOthers: widget.onCloseOtherDetailTabs,
    closeToRight: widget.onCloseDetailTabsToRight,
    closeAll: widget.onCloseAllDetailTabs,
  );

  Widget? _buildTabStrip(BuildContext context) {
    final select = widget.onSelectDetailTab;
    final tabs = widget.detailTabs;
    // 只有一个作品时不显示标签栏：单个标签没有切换价值，还额外占用图片空间。
    if (select == null || tabs.length <= 1) {
      return null;
    }
    final cfg = _resolvedZoneConfig;
    final maxTabWidth = cfg.effectiveTabsMaxWidth;
    return VenireSideDetailTabStrip(
      stripKey:
          widget.detailStripKey ??
          const ValueKey('ptilo_detail_multi_tab_strip'),
      tabs: tabs,
      activeTabId: widget.activeDetailTabId,
      onSelectTab: select,
      onCloseTab: widget.onCloseDetailTab,
      closeTooltip: context.detailStrings.tabClose,
      tabMenuActionsOf: (tab, index) =>
          _detailTabMenuActions(context, tab: tab, index: index),
      onReorderTabs: widget.onReorderDetailTabs,
      leading: widget.detailTabLeading,
      height: 48,
      maxTabWidth: maxTabWidth,
      maxLabelWidth: (maxTabWidth - 36).clamp(48, 240).toDouble(),
      tabStyle: switch (cfg.tabsStyle) {
        PtiloDetailTabsStyle.compact => VenireSideDetailTabStyle.compact,
        PtiloDetailTabsStyle.coverOnly => VenireSideDetailTabStyle.coverOnly,
        PtiloDetailTabsStyle.labelOnly => VenireSideDetailTabStyle.labelOnly,
        PtiloDetailTabsStyle.standard => VenireSideDetailTabStyle.standard,
      },
      trailing: [
        if (widget.onCloseAllDetailTabs != null)
          IconButton(
            key: const ValueKey('ptilo_detail_close_all_tabs'),
            tooltip: tabs.length > 1
                ? '${context.t.ptilo.detail_close} (${tabs.length})'
                : context.t.ptilo.detail_close,
            onPressed: widget.onCloseAllDetailTabs,
            icon: tabs.length > 1
                ? Badge.count(
                    count: tabs.length,
                    child: const GlyphIcon(AppGlyphs.close),
                  )
                : const GlyphIcon(AppGlyphs.close),
          ),
      ],
    );
  }

  Widget _wrapDetailWithMultiTabs(
    BuildContext context, {
    required PtiloDetailPlacement placement,
    required Widget body,
    required Widget? strip,
    required PtiloDetailTabsMode mode,
  }) {
    final inline = mode == PtiloDetailTabsMode.inline;
    final hover = mode == PtiloDetailTabsMode.hover;
    return SafeArea(
      top:
          strip != null &&
          (inline || hover) &&
          widget.isPhone &&
          placement == PtiloDetailPlacement.center,
      bottom: false,
      left: false,
      right: false,
      child: Stack(
        fit: StackFit.expand,
        children: [
          Column(
            children: [
              if (inline && strip != null) strip,
              Expanded(key: const ValueKey('detail_body'), child: body),
            ],
          ),
          if (hover && strip != null)
            VenireHoverDetailTabs(
              strip: strip,
              count: widget.detailTabs.length,
              showLabel: context.detailStrings.workTabs,
              hideLabel: context.detailStrings.hideWorkTabs,
            ),
        ],
      ),
    );
  }
}
