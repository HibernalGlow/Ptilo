part of 'ptilo_interactive_workspace.dart';

class _PtiloWorkspaceRuntimeSnapshot {
  const _PtiloWorkspaceRuntimeSnapshot({
    required this.tabHistory,
    required this.tabDetails,
    required this.showRecommendR18,
  });

  final List<PtiloTab> tabHistory;
  final Map<PtiloTab, _PtiloTabDetailStack> tabDetails;
  final bool showRecommendR18;
}

typedef _PtiloDetailTabEntry = ({PtiloArtworkItem artwork, int page});

/// 主工作台单个导航 Tab 内的多详情页标签栈：
/// - 从详情页内推荐图片/相关作品跳转时保留既有标签页；
/// - 若目标作品已在标签页中则直接复用切换，不重复新建；
/// - 切换标签页时保留每个标签的当前页码。
class _PtiloTabDetailStack {
  _PtiloTabDetailStack(PtiloArtworkItem artwork, {int page = 0})
    : tabs = [(artwork: artwork, page: page)],
      activeIndex = 0;

  final List<_PtiloDetailTabEntry> tabs;
  int activeIndex;

  _PtiloDetailTabEntry get active => tabs[activeIndex];

  static String tabIdOf(PtiloArtworkItem art) => '${art.sourceId}:${art.id}';

  static bool _sameArtwork(PtiloArtworkItem a, PtiloArtworkItem b) =>
      a.id == b.id && a.sourceId == b.sourceId;

  int indexOfArtwork(PtiloArtworkItem art) =>
      tabs.indexWhere((entry) => _sameArtwork(entry.artwork, art));

  int indexOfTabId(String tabId) =>
      tabs.indexWhere((entry) => tabIdOf(entry.artwork) == tabId);

  void openOrReuse(PtiloArtworkItem artwork, {int page = 0}) {
    final existingIdx = indexOfArtwork(artwork);
    if (existingIdx >= 0) {
      tabs[existingIdx] = (
        artwork: artwork,
        page: page != 0 ? page : tabs[existingIdx].page,
      );
      activeIndex = existingIdx;
      return;
    }
    tabs.add((artwork: artwork, page: page));
    activeIndex = tabs.length - 1;
  }

  void updateActivePage(int page) {
    if (tabs.isEmpty) return;
    final cur = tabs[activeIndex];
    if (cur.page != page) {
      tabs[activeIndex] = (artwork: cur.artwork, page: page);
    }
  }

  bool selectById(String tabId) {
    final idx = indexOfTabId(tabId);
    if (idx < 0) return false;
    activeIndex = idx;
    return true;
  }

  bool closeById(String tabId) {
    final idx = indexOfTabId(tabId);
    if (idx < 0) return tabs.isEmpty;
    tabs.removeAt(idx);
    if (tabs.isEmpty) {
      activeIndex = 0;
      return true;
    }
    if (activeIndex >= tabs.length) {
      activeIndex = tabs.length - 1;
    } else if (idx < activeIndex) {
      activeIndex -= 1;
    }
    return false;
  }

  bool closeActive() {
    if (tabs.isEmpty) return true;
    tabs.removeAt(activeIndex);
    if (tabs.isEmpty) {
      activeIndex = 0;
      return true;
    }
    if (activeIndex >= tabs.length) {
      activeIndex = tabs.length - 1;
    }
    return false;
  }

  /// 浏览器式「关闭其他标签页」：保留 [tabId]，若它已被关掉则回退到相邻标签。
  void closeOthersById(String tabId) {
    final keepIdx = indexOfTabId(tabId);
    if (keepIdx < 0 || tabs.length <= 1) return;
    final keep = tabs[keepIdx];
    tabs
      ..clear()
      ..add(keep);
    activeIndex = 0;
  }

  /// 浏览器式「关闭右侧标签页」：保留 [tabId] 及其左侧全部标签。
  void closeToRightById(String tabId) {
    final idx = indexOfTabId(tabId);
    if (idx < 0 || idx >= tabs.length - 1) return;
    tabs.removeRange(idx + 1, tabs.length);
    if (activeIndex > idx) activeIndex = idx;
  }

  /// 拖拽调序：索引按 Flutter 的「移除前目标位置」语义传入。
  void moveTab(int oldIndex, int newIndex) {
    if (oldIndex == newIndex) return;
    if (oldIndex < 0 || oldIndex >= tabs.length) return;
    if (newIndex < 0 || newIndex >= tabs.length) return;
    final activeEntry = active;
    final entry = tabs.removeAt(oldIndex);
    tabs.insert(newIndex, entry);
    final restored = tabs.indexWhere(
      (e) => _sameArtwork(e.artwork, activeEntry.artwork),
    );
    activeIndex = restored >= 0 ? restored : newIndex.clamp(0, tabs.length - 1);
  }
}
