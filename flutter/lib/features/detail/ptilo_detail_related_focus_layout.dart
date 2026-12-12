part of 'ptilo_detail_illust_modes.dart';

extension _PtiloDetailRelatedFocusLayout on _PtiloIllustInspectorPaneState {
  Widget _buildRelatedFocusStageOverlay(
    BuildContext context, {
    required PtiloArtworkItem art,
    required String primaryThumbUrl,
    required List<PtiloArtworkItem> related,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final relatedScopeKey = 'related:${art.id}';
    final filteredRelated = widget.controller.filterCollectionWithUnified(
      scope: 'related',
      scopeKey: relatedScopeKey,
      items: related,
    );
    return Positioned.fill(
      child: GestureDetector(
        key: const ValueKey('ptilo_detail_related_focus_stage'),
        onTap: _closeRelatedFocusStage,
        child: ColoredBox(
          color: Colors.black.withValues(alpha: 0.44),
          child: Center(
            child: FractionallySizedBox(
              widthFactor: _compact ? 0.95 : 0.88,
              heightFactor: _compact ? 0.90 : 0.88,
              child: GestureDetector(
                onTap: () {},
                child: Material(
                  color: scheme.surfaceContainerLow,
                  elevation: 12,
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(_compact ? 24 : 28),
                    side: BorderSide(
                      color: scheme.outlineVariant.withValues(alpha: 0.28),
                    ),
                  ),
                  clipBehavior: Clip.antiAlias,
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      children: [
                        Row(
                          children: [
                            Expanded(
                              child: Material(
                                color: scheme.surfaceContainerHigh,
                                shape: const StadiumBorder(),
                                clipBehavior: Clip.antiAlias,
                                child: InkWell(
                                  onTap: _closeRelatedFocusStage,
                                  child: Padding(
                                    padding: const EdgeInsets.symmetric(
                                      horizontal: 8,
                                      vertical: 6,
                                    ),
                                    child: Row(
                                      children: [
                                        ClipRRect(
                                          borderRadius: BorderRadius.circular(
                                            10,
                                          ),
                                          child: SizedBox(
                                            width: 34,
                                            height: 34,
                                            child: primaryThumbUrl.isNotEmpty
                                                ? PtiloAsyncImage(
                                                    url: primaryThumbUrl,
                                                    client: widget
                                                        .controller
                                                        .client,
                                                    fit: BoxFit.cover,
                                                    isThumbnail: true,
                                                    decodeLogicalWidth: 48,
                                                    fallbackTopColor:
                                                        scheme.primaryContainer,
                                                    fallbackBottomColor:
                                                        scheme.surfaceContainer,
                                                  )
                                                : ColoredBox(
                                                    color:
                                                        scheme.primaryContainer,
                                                  ),
                                          ),
                                        ),
                                        const SizedBox(width: 10),
                                        Expanded(
                                          child: Column(
                                            crossAxisAlignment:
                                                CrossAxisAlignment.start,
                                            mainAxisSize: MainAxisSize.min,
                                            children: [
                                              Text(
                                                '${context.t.ptilo.detail_related} · ${filteredRelated.length}',
                                                maxLines: 1,
                                                overflow: TextOverflow.ellipsis,
                                                style: Theme.of(context)
                                                    .textTheme
                                                    .titleSmall
                                                    ?.copyWith(
                                                      fontWeight:
                                                          FontWeight.w700,
                                                    ),
                                              ),
                                              Text(
                                                '源自《${art.title.trim().isEmpty ? context.t.ptilo.detail_untitled : art.title.trim()}》 · 点此返回原图',
                                                maxLines: 1,
                                                overflow: TextOverflow.ellipsis,
                                                style: Theme.of(context)
                                                    .textTheme
                                                    .labelSmall
                                                    ?.copyWith(
                                                      color: scheme
                                                          .onSurfaceVariant,
                                                    ),
                                              ),
                                            ],
                                          ),
                                        ),
                                      ],
                                    ),
                                  ),
                                ),
                              ),
                            ),
                            const SizedBox(width: 8),
                            PtiloCollectionFilterButton(
                              controller: widget.controller,
                              scopeKey: relatedScopeKey,
                              title: context.t.ptilo.detail_related,
                              subtitle: '共享搜索筛选全部能力，在相关作品中即时过滤',
                              totalCount: related.length,
                              compact: true,
                            ),
                            const SizedBox(width: 6),
                            IconButton.filledTonal(
                              onPressed: _closeRelatedFocusStage,
                              tooltip: '返回原图',
                              icon: const GlyphIcon(AppGlyphs.close, size: 18),
                            ),
                          ],
                        ),
                        if (widget.controller
                            .collectionFilterFor(relatedScopeKey)
                            .isActive) ...[
                          const SizedBox(height: 8),
                          Align(
                            alignment: Alignment.centerLeft,
                            child: PtiloCollectionActiveFilterChips(
                              controller: widget.controller,
                              scopeKey: relatedScopeKey,
                              totalCount: related.length,
                              filteredCount: filteredRelated.length,
                            ),
                          ),
                        ],
                        const SizedBox(height: 10),
                        Expanded(
                          child: LayoutBuilder(
                            builder: (context, gridBox) {
                              final cols = ((gridBox.maxWidth + 10) / 160)
                                  .floor()
                                  .clamp(2, 6);
                              return GridView.builder(
                                gridDelegate:
                                    SliverGridDelegateWithFixedCrossAxisCount(
                                      crossAxisCount: cols,
                                      mainAxisSpacing: 10,
                                      crossAxisSpacing: 10,
                                      childAspectRatio: 0.85,
                                    ),
                                itemCount: filteredRelated.length,
                                itemBuilder: (context, idx) {
                                  final item = filteredRelated[idx];
                                  return Material(
                                    color: scheme.surfaceContainerHigh,
                                    borderRadius: BorderRadius.circular(16),
                                    clipBehavior: Clip.antiAlias,
                                    child: InkWell(
                                      onTap: () {
                                        _closeRelatedFocusStage();
                                        widget.onOpenArtwork(item);
                                      },
                                      child: item.previewUrl.isNotEmpty
                                          ? PtiloAsyncImage(
                                              url: item.previewUrl,
                                              client: widget.controller.client,
                                              fit: BoxFit.cover,
                                              isThumbnail: true,
                                              decodeLogicalWidth: 200,
                                              fallbackTopColor:
                                                  scheme.surfaceContainerHigh,
                                              fallbackBottomColor:
                                                  scheme.surfaceContainer,
                                            )
                                          : Center(
                                              child: Text(
                                                item.title,
                                                maxLines: 2,
                                                textAlign: TextAlign.center,
                                                overflow: TextOverflow.ellipsis,
                                                style: Theme.of(context)
                                                    .textTheme
                                                    .labelSmall,
                                              ),
                                            ),
                                    ),
                                  );
                                },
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
          ),
        ),
      ),
    );
  }
}
