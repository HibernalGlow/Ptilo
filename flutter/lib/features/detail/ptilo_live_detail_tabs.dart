part of 'ptilo_detail_live_host.dart';

extension _LiveDetailTabs on _PtiloLiveDetailHostState {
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
