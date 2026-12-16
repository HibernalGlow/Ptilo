import 'package:flutter/foundation.dart';

import '../../../core/ptilo_x_client.dart';
import 'x_timeline_presenter.dart';

/// Mirrors Flare's `XqtTimelineTabItems.kt`:
/// Built-in X timeline tabs + dynamic pinnable Lists & Tags.
enum XHomeTabKind {
  forYou,
  following,
  popular,
  bookmarks,
  likes,
  deviceFollow,
  list,
  tag,
}

final class XHomeTimelineTab {
  const XHomeTimelineTab({
    required this.id,
    required this.kind,
    required this.title,
    this.listId,
    this.tag,
  });

  final String id;
  final XHomeTabKind kind;
  final String title;
  final String? listId;
  final String? tag;
}

/// Mirrors Flare's `HomeTimelineWithTabsPresenter.kt`:
/// Manages multi-tab home timelines (For You, Following, Popular, Bookmarks,
/// Likes, Device Follow, and Pinned Lists/Tags), holding one `XTimelinePresenter`
/// per tab so scrolling/items stay alive across tab switches.
final class XHomeTimelineTabsPresenter extends ChangeNotifier {
  XHomeTimelineTabsPresenter({required this.client}) {
    _tabs = _defaultTabs;
    _activeTabId = _tabs.first.id;
  }

  final PtiloXClient client;
  final Map<String, XTimelinePresenter> _presenters = {};
  List<XHomeTimelineTab> _tabs = const [];
  List<XHomeTimelineTab> _availablePinnable = const [];
  String _activeTabId = 'forYou';
  bool _loadingPinnable = false;

  static const List<XHomeTimelineTab> _defaultTabs = [
    XHomeTimelineTab(id: 'forYou', kind: XHomeTabKind.forYou, title: '推荐'),
    XHomeTimelineTab(id: 'following', kind: XHomeTabKind.following, title: '正在关注'),
    XHomeTimelineTab(id: 'popular', kind: XHomeTabKind.popular, title: '热门'),
    XHomeTimelineTab(id: 'bookmarks', kind: XHomeTabKind.bookmarks, title: '书签'),
    XHomeTimelineTab(id: 'likes', kind: XHomeTabKind.likes, title: '喜欢'),
    XHomeTimelineTab(
      id: 'deviceFollow',
      kind: XHomeTabKind.deviceFollow,
      title: '特别关注',
    ),
  ];

  List<XHomeTimelineTab> get tabs => _tabs;
  List<XHomeTimelineTab> get availablePinnable => _availablePinnable;
  String get activeTabId => _activeTabId;
  bool get loadingPinnable => _loadingPinnable;

  XHomeTimelineTab get activeTab => _tabs.firstWhere(
    (t) => t.id == _activeTabId,
    orElse: () => _tabs.first,
  );

  XTimelinePresenter presenterFor(XHomeTimelineTab tab) {
    return _presenters.putIfAbsent(tab.id, () {
      return XTimelinePresenter(
        client: client,
        id: tab.id,
        loader: (cursor) => switch (tab.kind) {
          XHomeTabKind.forYou => client.homeTimeline(cursor: cursor),
          XHomeTabKind.following => client.followingTimeline(cursor: cursor),
          XHomeTabKind.popular => client.popularTimeline(cursor: cursor),
          XHomeTabKind.bookmarks => client.bookmarkTimeline(cursor: cursor),
          XHomeTabKind.likes => client.likedTimeline(cursor: cursor),
          XHomeTabKind.deviceFollow =>
            client.deviceFollowTimeline(cursor: cursor),
          XHomeTabKind.list =>
            client.listTimeline(tab.listId ?? tab.id, cursor: cursor),
          XHomeTabKind.tag =>
            client.tagTimeline(tab.tag ?? tab.id, cursor: cursor),
        },
      );
    });
  }

  XTimelinePresenter get activePresenter => presenterFor(activeTab);

  void selectTab(String tabId) {
    if (_activeTabId == tabId) return;
    if (!_tabs.any((t) => t.id == tabId)) return;
    _activeTabId = tabId;
    notifyListeners();
    activePresenter.ensureLoaded();
  }

  Future<void> loadPinnableTabs() async {
    if (_loadingPinnable) return;
    _loadingPinnable = true;
    notifyListeners();
    try {
      final raw = await client.pinnableTabs();
      _availablePinnable = raw.map((item) {
        final kind = item['kind']?.toString() == 'list'
            ? XHomeTabKind.list
            : XHomeTabKind.tag;
        final id = item['id']?.toString() ?? '';
        final title = item['title']?.toString() ?? id;
        return XHomeTimelineTab(
          id: '${kind.name}:$id',
          kind: kind,
          title: title,
          listId: item['listId']?.toString(),
          tag: item['tag']?.toString(),
        );
      }).toList(growable: false);
    } catch (_) {
      // Non-fatal: built-in tabs remain usable.
    } finally {
      _loadingPinnable = false;
      notifyListeners();
    }
  }

  void togglePinTab(XHomeTimelineTab tab) {
    final exists = _tabs.any((t) => t.id == tab.id);
    if (exists) {
      if (_tabs.length <= 1) return;
      _tabs = _tabs.where((t) => t.id != tab.id).toList(growable: false);
      if (_activeTabId == tab.id) {
        _activeTabId = _tabs.first.id;
      }
    } else {
      _tabs = [..._tabs, tab];
    }
    notifyListeners();
  }

  void clearAll() {
    for (final p in _presenters.values) {
      p.clear();
    }
    notifyListeners();
  }

  @override
  void dispose() {
    for (final p in _presenters.values) {
      p.dispose();
    }
    _presenters.clear();
    super.dispose();
  }
}
