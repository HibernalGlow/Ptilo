part of 'ptilo_detail_illust_modes.dart';

extension _PtiloIllustLayout on _PtiloIllustInspectorPaneState {
  Widget _buildDetailLayout(
    BuildContext context, {
    required PtiloArtworkItem art,
    required List<String> pageUrls,
    required int totalPages,
    required List<PtiloArtworkItem> related,
    required PtiloDetailZoneConfig toolbarConfig,
    required Widget Function(double? fullWidth) buildCanvas,
    required Widget Function() buildGestureQuickStrip,
    required Widget Function() buildTopThumbnailDockBar,
    required Widget? thumbDock,
    required Widget Function({bool showCompactHeader}) buildIdentityCard,
    required Widget tagsCard,
    required Widget statsCard,
    Widget? cloudLinksCard,
    Widget? commentaryCard,
    PtiloExternalDetailExtras? externalExtras,
    required Widget Function({bool gridMode}) buildArtistMoreCard,
    required Widget Function({bool initialExpanded, bool preferLargerTiles})
    buildRelatedCard,
    required Widget Function({
      required bool compactTeaser,
      double maxListHeight,
    })
    buildCommentsCard,
  }) {
    final scheme = Theme.of(context).colorScheme;

    Widget controls() => Align(
      alignment: Alignment.centerRight,
      child: PtiloDetailUnifiedToolbar(
        config: toolbarConfig,
        presentationStyle: widget.presentationStyle,
        sidebarSide: widget.sidebarSide,
        sidebarPinned: widget.sidebarPinned,
        onOpenReader: () => _openMediaPage(_activePage),
        onTogglePinned: widget.onTogglePinned,
        onPinToBubble: widget.onPinToBubble,
        onChangeStyle: widget.onChangeStyle,
        onToggleDanmaku: widget.onToggleDanmaku,
        onClose: widget.onClose,
        onCollapseSide: () => _animateAxes(x: 1),
        onCustomize: widget.onCustomizeToolbar,
        danmakuEnabled: widget.danmakuEnabled,
        showArtistDrawerAction: false,
        moreMenuItemsBuilder: widget.moreMenuItemsBuilder,
      ),
    );

    Widget cards(
      List<Widget> children, {
      bool boost = false,
      bool bottom = false,
    }) => NotificationListener<ScrollNotification>(
      onNotification: (notification) {
        if (notification.depth != 0 ||
            notification.metrics.axis != Axis.vertical) {
          return false;
        }
        final pixels = notification.metrics.pixels;
        if (boost && related.isNotEmpty) {
          final next = SpatialAdaptiveEngine.resolveScrollBorrowTarget(
            scrollPx: pixels,
            currentlyBoosted: _relatedBoost,
          );
          _setRelatedBoost(next);
        }
        if (bottom &&
            !_bottomPullActive &&
            pixels >= 56 &&
            _expandY < SpatialAdaptiveEngine.snapDock &&
            _flipProgress < 0.5 &&
            !_settle.isAnimating) {
          _animateAxes(y: _compact ? 1 : SpatialAdaptiveEngine.snapDock);
        }
        return false;
      },
      child: SingleChildScrollView(
        controller: bottom ? _bottomScrollController : null,
        primary: bottom ? false : null,
        physics: bottom ? const AlwaysScrollableScrollPhysics() : null,
        dragStartBehavior: bottom
            ? DragStartBehavior.down
            : DragStartBehavior.start,
        padding: EdgeInsets.fromLTRB(10, 8, 10, bottom ? 64 : 16),
        child: VenireAutoLayout(
          spacing: 10,
          role: VenireMotionRole.surfaceBento,
          children: [
            for (var i = 0; i < children.length; i++)
              PtiloDetailBentoCardTransition(
                artworkKey: '${art.sourceId}:${art.id}',
                direction: widget.transitionDirection,
                staggerIndex: i,
                child: children[i],
              ),
          ],
        ),
      ),
    );

    final resolvedBooruMeta =
        widget.booruMetaOverride ??
        (art.sourceId != 'pixiv' && externalExtras != null
            ? PtiloBooruExtensionMeta(
                sourceDisplayName: art.sourceId,
                nativeId: art.id,
                ratingLabel: art.isR18 ? 'R-18' : '全年龄',
                score: art.bookmarkCount,
                sourceUrl: externalExtras.sourceUrl,
                notes: [
                  for (final n in externalExtras.notes)
                    PtiloBooruNote(
                      id: n.id,
                      body: n.plainBody.isNotEmpty ? n.plainBody : n.body,
                      x: n.x,
                      y: n.y,
                      width: n.width,
                      height: n.height,
                    ),
                ],
              )
            : null);
    final extension = resolvedBooruMeta == null
        ? null
        : PtiloDetailExtensionSlotsCard(
            artwork: art,
            booruMeta: resolvedBooruMeta,
            onOpenPixivOrigin: (_) => _openMediaPage(_activePage),
            onSearchPoolTag: widget.onOpenTagSearch,
            sourceDisplayName:
                widget.controller.sourceCapabilities.displayNameOf,
          );

    final detailBody = LayoutBuilder(
      builder: (context, box) => ListenableBuilder(
        listenable: _spatialFrame,
        builder: (context, _) {
          _viewportWidth = box.maxWidth;
          _viewportHeight = box.maxHeight;
          _compact = widget.isPhone || box.maxWidth < 640;
          final geometry = SpatialAdaptiveEngine.computeLayout(
            canvasWidth: box.maxWidth,
            canvasHeight: box.maxHeight,
            imageAspectRatio: _displayAspectRatio,
            expandX: _expandX,
            expandY: _expandY,
            flipProgress: _flipProgress,
            isCompactScreen: _compact,
            isMultiPage: totalPages > 1,
            // 多图切页已内嵌到 VenireDetailMediaView，顶部不再占外部缩略条高度。
            thumbnailBarHeight: totalPages > 1 ? 0.0 : 60.0,
            relatedFocusBoost: _relatedFocusBoostValue,
          );
          _sideFirst = geometry.isSideFirstLayout;

          final moduleOrder = toolbarConfig.normalizedModuleOrder();
          final Widget stageContent;
          if (_sideFirst) {
            stageContent = _buildSideFirstLayout(
              context,
              box: box,
              geometry: geometry,
              moduleOrder: moduleOrder,
              controls: controls,
              cards: cards,
              thumbDock: thumbDock,
              extension: extension,
              cloudLinksCard: cloudLinksCard,
              commentaryCard: commentaryCard,
              buildCanvas: buildCanvas,
              buildIdentityCard: buildIdentityCard,
              tagsCard: tagsCard,
              statsCard: statsCard,
              buildArtistMoreCard: buildArtistMoreCard,
              buildRelatedCard: buildRelatedCard,
              buildCommentsCard: buildCommentsCard,
            );
          } else {
            stageContent = _buildStackedSpatialLayout(
              context,
              box: box,
              geometry: geometry,
              moduleOrder: moduleOrder,
              totalPages: totalPages,
              cards: cards,
              thumbDock: thumbDock,
              extension: extension,
              cloudLinksCard: cloudLinksCard,
              commentaryCard: commentaryCard,
              buildCanvas: buildCanvas,
              buildGestureQuickStrip: buildGestureQuickStrip,
              buildTopThumbnailDockBar: buildTopThumbnailDockBar,
              buildIdentityCard: buildIdentityCard,
              tagsCard: tagsCard,
              statsCard: statsCard,
              buildArtistMoreCard: buildArtistMoreCard,
              buildRelatedCard: buildRelatedCard,
              buildCommentsCard: buildCommentsCard,
            );
          }

          return Stack(
            fit: StackFit.expand,
            children: [
              stageContent,
              // 左滑进入全屏阅读器右侧半圆角跟随胶囊（1:1 CMP SpatialLeftSwipeViewerCue）
              if (_viewerSwipeProgress > 0.04)
                Positioned(
                  right: 0,
                  top: 0,
                  bottom: 0,
                  child: Center(
                    child: Transform.translate(
                      offset: Offset(
                        24.0 * (1.0 - _viewerSwipeProgress.clamp(0.0, 1.0)),
                        0,
                      ),
                      child: Material(
                        key: const ValueKey('ptilo_detail_open_viewer_pill'),
                        color: _viewerSwipeProgress >= 0.42
                            ? scheme.primaryContainer
                            : scheme.surfaceContainerHighest.withValues(
                                alpha: 0.94,
                              ),
                        shape: RoundedRectangleBorder(
                          borderRadius: const BorderRadius.horizontal(
                            left: Radius.circular(24),
                          ),
                          side: BorderSide(
                            color: _viewerSwipeProgress >= 0.42
                                ? scheme.primary.withValues(alpha: 0.35)
                                : scheme.outlineVariant.withValues(alpha: 0.28),
                          ),
                        ),
                        elevation: 6,
                        child: Padding(
                          padding: const EdgeInsets.fromLTRB(12, 10, 16, 10),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              GlyphIcon(
                                AppGlyphs.chevronBack,
                                size: 16,
                                color: _viewerSwipeProgress >= 0.42
                                    ? scheme.onPrimaryContainer
                                    : scheme.onSurface,
                              ),
                              const SizedBox(width: 4),
                              GlyphIcon(
                                AppGlyphs.openBook,
                                fill: 1.0,
                                size: 15,
                                color: _viewerSwipeProgress >= 0.42
                                    ? scheme.onPrimaryContainer
                                    : scheme.onSurface,
                              ),
                              const SizedBox(width: 6),
                              Text(
                                _viewerSwipeProgress >= 0.42
                                    ? context.t.ptilo.detail_reader_release
                                    : context.t.ptilo.detail_reader_swipe,
                                style: Theme.of(context).textTheme.labelLarge
                                    ?.copyWith(
                                      color: _viewerSwipeProgress >= 0.42
                                          ? scheme.onPrimaryContainer
                                          : scheme.onSurface,
                                      fontWeight: FontWeight.w700,
                                    ),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
              // 任意轴展开时统一底部居中唯一一颗 Expressive 浮动收起胶囊
              if (geometry.showUnifiedCollapsePill)
                Positioned(
                  left: 0,
                  right: 0,
                  bottom: 16,
                  child: Center(
                    child: Material(
                      key: const ValueKey('ptilo_detail_unified_collapse_pill'),
                      color: scheme.primaryContainer,
                      shape: StadiumBorder(
                        side: BorderSide(
                          color: scheme.primary.withValues(alpha: 0.24),
                        ),
                      ),
                      elevation: 6,
                      clipBehavior: Clip.antiAlias,
                      child: InkWell(
                        onTap: _collapseAllAxes,
                        child: Padding(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 18,
                            vertical: 10,
                          ),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              GlyphIcon(
                                AppGlyphs.chevronDown,
                                size: 16,
                                color: scheme.onPrimaryContainer,
                              ),
                              const SizedBox(width: 6),
                              Text(
                                _flipProgress > 0.12
                                    ? context.t.ptilo.detail_restore_image
                                    : context.t.ptilo.collapse,
                                style: Theme.of(context).textTheme.labelLarge
                                    ?.copyWith(
                                      color: scheme.onPrimaryContainer,
                                      fontWeight: FontWeight.w700,
                                    ),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
              // 专注瀑布流舞台浮层（1:1 CMP SpatialRelatedFocusStageOverlay）
              if (_showRelatedFocusStage && related.isNotEmpty)
                _buildRelatedFocusStageOverlay(
                  context,
                  art: art,
                  primaryThumbUrl: pageUrls.isNotEmpty
                      ? pageUrls[_activePage.clamp(0, pageUrls.length - 1)]
                      : art.previewUrl,
                  related: related,
                ),
            ],
          );
        },
      ),
    );

    if (effectivePtiloDetailPresentationStyle(
          context,
          widget.presentationStyle,
        ) ==
        PtiloDetailPresentationStyle.floatingCenter) {
      return VenireHoverRevealOverlay(
        overlayKey: const ValueKey('ptilo_detail_centered_hover_back_overlay'),
        triggerHeight: 88,
        alignment: Alignment.topLeft,
        padding: const EdgeInsets.all(12),
        hiddenOffset: const Offset(-0.12, 0),
        overlay: VenireHoverBackPill(
          key: const ValueKey('ptilo_detail_canvas_hover_back_btn'),
          label: context.t.ptilo.back,
          onTap: widget.onClose,
        ),
        child: detailBody,
      );
    }
    return detailBody;
  }

  List<Widget> _orderModules(
    List<String> order,
    Map<String, List<Widget>> buckets, {
    Set<String>? allowIds,
  }) {
    final out = <Widget>[];
    for (final id in order) {
      if (allowIds != null && !allowIds.contains(id)) continue;
      final list = buckets[id];
      if (list != null) out.addAll(list);
    }
    return out;
  }

  Widget _buildSideFirstLayout(
    BuildContext context, {
    required BoxConstraints box,
    required SpatialCanvasGeometry geometry,
    required List<String> moduleOrder,
    required Widget Function() controls,
    required Widget Function(List<Widget>, {bool boost, bool bottom}) cards,
    required Widget? thumbDock,
    required Widget? extension,
    Widget? cloudLinksCard,
    Widget? commentaryCard,
    required Widget Function(double? fullWidth) buildCanvas,
    required Widget Function({bool showCompactHeader}) buildIdentityCard,
    required Widget tagsCard,
    required Widget statsCard,
    required Widget Function({bool gridMode}) buildArtistMoreCard,
    required Widget Function({bool initialExpanded, bool preferLargerTiles})
    buildRelatedCard,
    required Widget Function({
      required bool compactTeaser,
      double maxListHeight,
    })
    buildCommentsCard,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final topology = geometry.bentoTopology;
    final flank = topology == SpatialBentoTopology.flankingThreeColumn;
    final dual = topology == SpatialBentoTopology.leftHeroDualBento;
    final spacious = flank || dual;
    final rightWidth = geometry.sidePanelRect.width.clamp(0.0, box.maxWidth);
    final leftWidth = flank ? geometry.leftWingPanelRect.width : 0.0;
    final collapsed = _expandX > 0.5 || rightWidth < 208;
    final boost = _relatedFocusBoostValue;
    final leftFlex = ((0.48 - 0.14 * boost) * 100).round();
    final rightFlex = ((0.52 + 0.14 * boost) * 100).round();

    final extras = <Widget>[?cloudLinksCard, ?commentaryCard];
    final spaciousBuckets = <String, List<Widget>>{
      PtiloDetailModuleIds.tabs: [?widget.moduleTabs],
      PtiloDetailModuleIds.identity: [buildIdentityCard()],
      PtiloDetailModuleIds.tags: [tagsCard],
      PtiloDetailModuleIds.comments: [
        buildCommentsCard(
          compactTeaser: false,
          maxListHeight: flank ? 260 : 220,
        ),
      ],
      PtiloDetailModuleIds.artistMore: [
        buildArtistMoreCard(gridMode: spacious),
      ],
      PtiloDetailModuleIds.related: [
        buildRelatedCard(initialExpanded: true, preferLargerTiles: spacious),
      ],
      PtiloDetailModuleIds.stats: [?extension, ...extras, statsCard],
    };
    final leftCards = _orderModules(
      moduleOrder,
      spaciousBuckets,
      allowIds: const {
        PtiloDetailModuleIds.tabs,
        PtiloDetailModuleIds.identity,
        PtiloDetailModuleIds.tags,
        PtiloDetailModuleIds.stats,
        PtiloDetailModuleIds.artistMore,
      },
    );
    final rightCards = _orderModules(
      moduleOrder,
      spaciousBuckets,
      allowIds: const {
        PtiloDetailModuleIds.comments,
        PtiloDetailModuleIds.related,
      },
    );
    final singleColumnCards = _orderModules(moduleOrder, {
      PtiloDetailModuleIds.tabs: [?widget.moduleTabs],
      PtiloDetailModuleIds.identity: [buildIdentityCard()],
      PtiloDetailModuleIds.tags: [tagsCard],
      PtiloDetailModuleIds.comments: [buildCommentsCard(compactTeaser: false)],
      PtiloDetailModuleIds.artistMore: [buildArtistMoreCard(gridMode: false)],
      PtiloDetailModuleIds.related: [buildRelatedCard(initialExpanded: true)],
      PtiloDetailModuleIds.stats: [...extras, statsCard, ?extension],
    });

    return Stack(
      children: [
        Positioned.fill(
          child: Row(
            children: [
              if (flank && leftWidth >= 208)
                SizedBox(width: leftWidth, child: cards(leftCards)),
              Expanded(
                child: Padding(
                  padding: const EdgeInsets.all(8),
                  child: Column(
                    children: [
                      Expanded(child: buildCanvas(null)),
                      ?widget.belowImageTabs,
                    ],
                  ),
                ),
              ),
              if (rightWidth >= 208)
                SizedBox(
                  width: rightWidth,
                  child: Column(
                    children: [
                      Padding(
                        padding: const EdgeInsets.fromLTRB(8, 6, 8, 2),
                        child: controls(),
                      ),
                      if (thumbDock != null)
                        Padding(
                          padding: const EdgeInsets.symmetric(vertical: 4),
                          child: Center(child: thumbDock),
                        ),
                      Expanded(
                        child: flank
                            ? cards(rightCards, boost: true)
                            : dual && rightWidth >= 460
                            ? Row(
                                children: [
                                  Expanded(
                                    flex: leftFlex,
                                    child: cards(leftCards),
                                  ),
                                  Expanded(
                                    flex: rightFlex,
                                    child: cards(rightCards, boost: true),
                                  ),
                                ],
                              )
                            : cards(singleColumnCards, boost: true),
                      ),
                    ],
                  ),
                ),
            ],
          ),
        ),
        // 宽屏侧栏折叠后：右侧居中显示「‹ 展开详情」胶囊（1:1 CMP）
        if (collapsed)
          Positioned(
            right: 12,
            top: 0,
            bottom: 0,
            child: Center(
              child: Material(
                key: const ValueKey('ptilo_detail_expand_side_pill'),
                color: scheme.primaryContainer.withValues(alpha: 0.94),
                shape: const StadiumBorder(),
                elevation: 6,
                clipBehavior: Clip.antiAlias,
                child: InkWell(
                  onTap: _collapseAllAxes,
                  child: Padding(
                    padding: const EdgeInsets.fromLTRB(10, 8, 14, 8),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        GlyphIcon(
                          AppGlyphs.chevronBack,
                          size: 16,
                          color: scheme.onPrimaryContainer,
                        ),
                        const SizedBox(width: 4),
                        Text(
                          '展开详情',
                          style: Theme.of(context).textTheme.labelMedium
                              ?.copyWith(
                                color: scheme.onPrimaryContainer,
                                fontWeight: FontWeight.w700,
                              ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ),
      ],
    );
  }

  Widget _buildStackedSpatialLayout(
    BuildContext context, {
    required BoxConstraints box,
    required SpatialCanvasGeometry geometry,
    required List<String> moduleOrder,
    required int totalPages,
    required Widget Function(List<Widget>, {bool boost, bool bottom}) cards,
    required Widget? thumbDock,
    required Widget? extension,
    Widget? cloudLinksCard,
    Widget? commentaryCard,
    required Widget Function(double? fullWidth) buildCanvas,
    required Widget Function() buildGestureQuickStrip,
    required Widget Function() buildTopThumbnailDockBar,
    required Widget Function({bool showCompactHeader}) buildIdentityCard,
    required Widget tagsCard,
    required Widget statsCard,
    required Widget Function({bool gridMode}) buildArtistMoreCard,
    required Widget Function({bool initialExpanded, bool preferLargerTiles})
    buildRelatedCard,
    required Widget Function({
      required bool compactTeaser,
      double maxListHeight,
    })
    buildCommentsCard,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final panelRect = geometry.bottomPanelRect;
    final panelH = panelRect.height.clamp(
      math.min(116.0, box.maxHeight),
      box.maxHeight,
    );
    final panelW = panelRect.width.clamp(0.0, box.maxWidth);
    final ample =
        panelH >= 340 || geometry.stage == ImagePresentationStage.thumbnail;
    final twoColumns = !_compact && panelW >= 680;
    final framelessBottom = twoColumns && !_compact;
    final showCompactHeader =
        geometry.stage != ImagePresentationStage.thumbnail || totalPages > 1;
    final foldCommentsFirst = _flipProgress > 0.35;
    // Keep the docked canvas layout while it fades into the thumbnail.
    // A collapsing viewport can be smaller than the pager and comment lanes.
    final viewportHeight = geometry.mediaRect.height.clamp(1.0, box.maxHeight);
    final canvasHeight = geometry.thumbnailDockAlpha > 0
        ? math.max(120.0, viewportHeight)
        : viewportHeight;

    final commentsWidget = buildCommentsCard(
      compactTeaser: !ample && !foldCommentsFirst,
      maxListHeight: 200,
    );

    return Stack(
      fit: StackFit.expand,
      children: [
        // Keep the canvas mounted as it fades, so the drag can reverse
        // without cancelling the recognizer or recreating the image pager.
        Positioned(
          left: geometry.mediaRect.left,
          top: geometry.mediaRect.top,
          width: geometry.mediaRect.width.clamp(1.0, box.maxWidth),
          height: viewportHeight,
          child: Offstage(
            offstage: geometry.mediaContentAlpha <= 0.01,
            child: Opacity(
              opacity: geometry.mediaContentAlpha.clamp(0.0, 1.0),
              child: Transform(
                alignment: const Alignment(0.0, -0.84),
                transform: Matrix4.identity()
                  ..setEntry(3, 2, 0.0015)
                  ..rotateX(-geometry.flipTiltDegrees * math.pi / 180.0),
                transformHitTests: false,
                child: ClipRect(
                  child: OverflowBox(
                    alignment: Alignment.topCenter,
                    minHeight: canvasHeight,
                    maxHeight: canvasHeight,
                    child: buildCanvas(geometry.baseImageRect.width),
                  ),
                ),
              ),
            ),
          ),
        ),

        // 层 2：顶部停靠缩略图条（上滑展开 / 下拉 3D 翻折收起态）
        if (geometry.thumbnailDockAlpha > 0.02 &&
            !geometry.thumbnailMergedIntoSidePanel)
          Positioned(
            top: 6,
            right: 12,
            width:
                (_compact
                        ? box.maxWidth - 24
                        : box.maxWidth - geometry.sidePanelRect.width - 24)
                    .clamp(160.0, box.maxWidth),
            child: Opacity(
              opacity: geometry.thumbnailDockAlpha.clamp(0.0, 1.0),
              child: buildTopThumbnailDockBar(),
            ),
          ),

        // 层 3：Y 轴底部便当区（宽屏双列无外框 / 窄屏圆角面板，全区域支持横向右滑侧栏与左滑进阅读器）
        if (panelW > 2 && panelH > 2)
          Positioned(
            // Dock and top controls enter/leave independently of this drag.
            key: const ValueKey('ptilo_detail_bottom_panel'),
            left: panelRect.left,
            top: box.maxHeight - panelH,
            width: panelW.toDouble(),
            height: panelH.toDouble(),
            child: Listener(
              onPointerSignal: (event) =>
                  _onScrollSignal(event, fromCanvas: false),
              onPointerCancel: (_) => _cancelBottomPull(),
              child: GestureDetector(
                behavior: HitTestBehavior.translucent,
                onHorizontalDragStart: (_) => _beginDrag(fromCanvas: false),
                onHorizontalDragUpdate: (d) =>
                    _updateDrag(d.delta.dx, horizontal: true),
                onHorizontalDragEnd: (d) => _endDrag(d.primaryVelocity ?? 0),
                onHorizontalDragCancel: () {
                  if (_dragLock == SpatialAxisLock.horizontalX ||
                      _dragLock == SpatialAxisLock.openViewer) {
                    _cancelDrag();
                  }
                },
                child: Material(
                  color: framelessBottom
                      ? Colors.transparent
                      : scheme.surfaceContainerLow.withValues(alpha: 0.96),
                  elevation: framelessBottom ? 0 : 3,
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.vertical(
                      top: Radius.circular(
                        geometry.stage == ImagePresentationStage.thumbnail
                            ? 24
                            : 26,
                      ),
                      bottom: Radius.circular(twoColumns ? 22 : 0),
                    ),
                    side: framelessBottom
                        ? BorderSide.none
                        : BorderSide(
                            color: scheme.outlineVariant.withValues(
                              alpha: 0.22,
                            ),
                          ),
                  ),
                  clipBehavior: Clip.antiAlias,
                  child: Column(
                    children: [
                      ?widget.belowImageTabs,
                      Padding(
                        padding: const EdgeInsets.symmetric(horizontal: 10),
                        child: buildGestureQuickStrip(),
                      ),
                      if (thumbDock != null &&
                          geometry.thumbnailDockAlpha < 0.45 &&
                          panelH >= (widget.belowImageTabs == null ? 105 : 153))
                        Padding(
                          padding: const EdgeInsets.only(bottom: 4),
                          child: Center(child: thumbDock),
                        ),
                      Expanded(
                        child: Builder(
                          builder: (_) {
                            final stackedBuckets = <String, List<Widget>>{
                              PtiloDetailModuleIds.tabs: [?widget.moduleTabs],
                              PtiloDetailModuleIds.identity: [
                                buildIdentityCard(
                                  showCompactHeader: showCompactHeader,
                                ),
                                ?extension,
                                ?cloudLinksCard,
                                ?commentaryCard,
                              ],
                              PtiloDetailModuleIds.tags: [tagsCard],
                              PtiloDetailModuleIds.comments: [commentsWidget],
                              PtiloDetailModuleIds.artistMore: [
                                if (_expandX < 0.25 && (twoColumns || ample))
                                  buildArtistMoreCard(gridMode: false),
                              ],
                              PtiloDetailModuleIds.related: [
                                if (_expandX < 0.25)
                                  buildRelatedCard(initialExpanded: ample),
                              ],
                              PtiloDetailModuleIds.stats: [
                                if (_expandX < 0.25) statsCard,
                              ],
                            };
                            if (twoColumns) {
                              return Row(
                                children: [
                                  Expanded(
                                    child: cards(
                                      _orderModules(
                                        moduleOrder,
                                        stackedBuckets,
                                        allowIds: const {
                                          PtiloDetailModuleIds.identity,
                                          PtiloDetailModuleIds.tabs,
                                          PtiloDetailModuleIds.stats,
                                          PtiloDetailModuleIds.artistMore,
                                        },
                                      ),
                                      bottom: true,
                                    ),
                                  ),
                                  Expanded(
                                    child: cards(
                                      _orderModules(
                                        moduleOrder,
                                        stackedBuckets,
                                        allowIds: const {
                                          PtiloDetailModuleIds.tags,
                                          PtiloDetailModuleIds.comments,
                                          PtiloDetailModuleIds.related,
                                        },
                                      ),
                                      bottom: true,
                                    ),
                                  ),
                                ],
                              );
                            }
                            // 3D 下拉翻折直达评论（1:1 CMP）
                            final effectiveOrder = foldCommentsFirst
                                ? <String>[
                                    PtiloDetailModuleIds.identity,
                                    PtiloDetailModuleIds.comments,
                                    ...moduleOrder.where(
                                      (id) =>
                                          id != PtiloDetailModuleIds.identity &&
                                          id != PtiloDetailModuleIds.comments,
                                    ),
                                  ]
                                : moduleOrder;
                            return cards(
                              _orderModules(effectiveOrder, stackedBuckets),
                              bottom: true,
                            );
                          },
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),

        // 层 4：X 轴右滑展开的「作者与属性」侧栏抽屉（1:1 CMP SpatialCompactSideDrawer）
        if (geometry.sidePanelRect.width > 2)
          Positioned(
            left: geometry.sidePanelRect.left,
            top: geometry.sidePanelRect.top,
            width: geometry.sidePanelRect.width.clamp(0.0, box.maxWidth),
            height: geometry.sidePanelRect.height,
            child: GestureDetector(
              dragStartBehavior: DragStartBehavior.down,
              onHorizontalDragStart: (_) => _beginDrag(fromCanvas: false),
              onHorizontalDragUpdate: (d) =>
                  _updateDrag(d.delta.dx, horizontal: true),
              onHorizontalDragEnd: (d) => _endDrag(d.primaryVelocity ?? 0),
              onHorizontalDragCancel: () {
                if (_dragLock == SpatialAxisLock.horizontalX ||
                    _dragLock == SpatialAxisLock.openViewer) {
                  _cancelDrag();
                }
              },
              child: Material(
                key: const ValueKey('ptilo_detail_x_axis_artist_drawer'),
                color: scheme.surfaceContainerLow.withValues(alpha: 0.96),
                elevation: 6,
                shape: RoundedRectangleBorder(
                  borderRadius: (_compact && _expandX > 0.85)
                      ? BorderRadius.zero
                      : const BorderRadius.horizontal(
                          right: Radius.circular(26),
                        ),
                  side: (_compact && _expandX > 0.85)
                      ? BorderSide.none
                      : BorderSide(
                          color: scheme.outlineVariant.withValues(alpha: 0.24),
                        ),
                ),
                clipBehavior: Clip.antiAlias,
                // Reveal a usable drawer rather than laying out its controls
                // inside a sliver of width while the drawer is opening.
                child: OverflowBox(
                  alignment: Alignment.topLeft,
                  minWidth: math.min(280, box.maxWidth),
                  maxWidth: math.max(
                    math.min(280, box.maxWidth),
                    geometry.sidePanelRect.width,
                  ),
                  child: SingleChildScrollView(
                    padding: const EdgeInsets.fromLTRB(12, 14, 12, 68),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Row(
                          children: [
                            GlyphIcon(
                              AppGlyphs.account,
                              fill: 1.0,
                              size: 16,
                              color: scheme.primary,
                            ),
                            const SizedBox(width: 6),
                            Expanded(
                              child: Text(
                                '作者与属性',
                                style: Theme.of(context).textTheme.titleSmall
                                    ?.copyWith(fontWeight: FontWeight.w800),
                              ),
                            ),
                            if (widget.controller
                                .detailedArtwork(widget.artwork)
                                .artistId
                                .isNotEmpty)
                              TextButton(
                                onPressed: widget.onOpenArtist,
                                child: Text(context.t.ptilo.artist_homepage),
                              ),
                            IconButton.filledTonal(
                              onPressed: () => _animateAxes(x: 0),
                              icon: const GlyphIcon(
                                AppGlyphs.arrowBack,
                                size: 16,
                              ),
                              tooltip: '收起侧栏',
                            ),
                          ],
                        ),
                        if (geometry.thumbnailMergedIntoSidePanel &&
                            geometry.thumbnailDockAlpha > 0.05) ...[
                          const SizedBox(height: 8),
                          Opacity(
                            opacity: geometry.thumbnailDockAlpha.clamp(
                              0.0,
                              1.0,
                            ),
                            child: buildTopThumbnailDockBar(),
                          ),
                        ],
                        const SizedBox(height: 8),
                        buildIdentityCard(showCompactHeader: true),
                        const SizedBox(height: 10),
                        buildArtistMoreCard(gridMode: false),
                        const SizedBox(height: 10),
                        buildRelatedCard(initialExpanded: true),
                        const SizedBox(height: 10),
                        statsCard,
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ),
      ],
    );
  }
}
