part of 'ptilo_detail_illust_modes.dart';

extension _InspectorDanmaku on _PtiloIllustInspectorPaneState {
  Widget _wrapDetailDanmaku(
    Widget stage, {
    required PtiloArtworkItem art,
    required List<PtiloIllustComment> comments,
  }) {
    final store = widget.settingsStore;
    if (store == null) return stage;
    final cfg = PtiloDanmakuConfig.fromStore(store);
    if (!cfg.enabled || !cfg.showInDetail) return stage;
    final items = <({String text, DanmakuSource source})>[
      for (final cm in comments)
        (text: cm.comment, source: DanmakuSource.comments),
      for (final tag in art.tags.take(8))
        (text: '#$tag', source: DanmakuSource.tags),
    ];
    if (items.isEmpty) return stage;
    final bands = cfg.resolvedVerticalBands();
    return Stack(
      fit: StackFit.expand,
      children: [
        stage,
        Align(
          alignment: Alignment(
            0,
            bands.isEmpty ? -1.0 : (bands.first.$1 * 2 - 1.0),
          ),
          child: PtiloDanmakuOverlay(
            items: items,
            enabledSources: widget.controller.danmakuSources,
            config: cfg,
          ),
        ),
      ],
    );
  }
}
