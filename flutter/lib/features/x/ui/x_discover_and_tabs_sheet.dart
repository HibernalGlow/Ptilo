import 'package:flutter/material.dart';

import '../presenter/x_home_timeline_tabs_presenter.dart';
import '../presenter/x_search_discover_presenter.dart';

/// Pure Venire MD3E discover panel (Trends + Recommended Users) mirroring
/// Flare's `SearchDiscoverPresenter` UI.
class XDiscoverPanel extends StatelessWidget {
  const XDiscoverPanel({
    super.key,
    required this.presenter,
    required this.onSelectTrend,
    required this.onOpenUser,
  });

  final XSearchDiscoverPresenter presenter;
  final ValueChanged<String> onSelectTrend;
  final void Function(String userId, String? handle) onOpenUser;

  @override
  Widget build(BuildContext context) {
    final tt = Theme.of(context).textTheme;
    return ListenableBuilder(
      listenable: presenter,
      builder: (context, _) {
        if (presenter.loadingDiscover &&
            presenter.trends.isEmpty &&
            presenter.recommendedUsers.isEmpty) {
          return const Center(child: CircularProgressIndicator());
        }
        return ListView(
          padding: const EdgeInsets.all(16),
          children: [
            Row(
              children: [
                Text('热门趋势', style: tt.titleMedium),
                const Spacer(),
                IconButton(
                  tooltip: '刷新探索',
                  onPressed: presenter.loadingDiscover
                      ? null
                      : presenter.refreshDiscover,
                  icon: const Icon(Icons.refresh_rounded),
                ),
              ],
            ),
            const SizedBox(height: 8),
            if (presenter.trends.isEmpty)
              const Text('暂无趋势数据')
            else
              for (final trend in presenter.trends)
                Card(
                  margin: const EdgeInsets.only(bottom: 6),
                  child: ListTile(
                    leading: const Icon(Icons.trending_up_rounded),
                    title: Text(trend['name']?.toString() ?? ''),
                    subtitle: Text(
                      [
                        trend['domainContext']?.toString() ?? '',
                        trend['tweetVolume']?.toString() ?? '',
                      ].where((s) => s.isNotEmpty).join(' · '),
                    ),
                    onTap: () {
                      final q = trend['query']?.toString() ??
                          trend['name']?.toString() ??
                          '';
                      if (q.isNotEmpty) onSelectTrend(q);
                    },
                  ),
                ),
            const SizedBox(height: 16),
            Text('推荐关注', style: tt.titleMedium),
            const SizedBox(height: 8),
            if (presenter.recommendedUsers.isEmpty)
              const Text('暂无推荐用户')
            else
              for (final user in presenter.recommendedUsers)
                Card(
                  margin: const EdgeInsets.only(bottom: 6),
                  child: ListTile(
                    leading: const CircleAvatar(
                      child: Icon(Icons.person_outline_rounded),
                    ),
                    title: Text(
                      user['name']?.toString() ??
                          user['handle']?.toString() ??
                          '',
                    ),
                    subtitle: Text('@${user['handle'] ?? ''}'),
                    onTap: () {
                      final uid = user['id']?.toString() ?? '';
                      if (uid.isNotEmpty) {
                        onOpenUser(uid, user['handle']?.toString());
                      }
                    },
                  ),
                ),
          ],
        );
      },
    );
  }
}

/// Modal sheet to manage pinned home timeline tabs (mirroring Flare's
/// `PinnedTimelinesManagementSheet`).
class XPinnableTabsSheet extends StatelessWidget {
  const XPinnableTabsSheet({super.key, required this.presenter});

  final XHomeTimelineTabsPresenter presenter;

  static Future<void> show(
    BuildContext context,
    XHomeTimelineTabsPresenter presenter,
  ) {
    presenter.loadPinnableTabs();
    return showModalBottomSheet<void>(
      context: context,
      useSafeArea: true,
      builder: (_) => XPinnableTabsSheet(presenter: presenter),
    );
  }

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: presenter,
      builder: (context, _) {
        final pinnedIds = presenter.tabs.map((t) => t.id).toSet();
        return Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Text(
                    '管理主页时间线标签',
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                  const Spacer(),
                  if (presenter.loadingPinnable)
                    const SizedBox(
                      width: 18,
                      height: 18,
                      child: CircularProgressIndicator(strokeWidth: 2),
                    ),
                ],
              ),
              const SizedBox(height: 12),
              Text('已固定标签', style: Theme.of(context).textTheme.labelLarge),
              const SizedBox(height: 6),
              Wrap(
                spacing: 8,
                runSpacing: 6,
                children: [
                  for (final tab in presenter.tabs)
                    InputChip(
                      label: Text(tab.title),
                      onDeleted: presenter.tabs.length > 1
                          ? () => presenter.togglePinTab(tab)
                          : null,
                    ),
                ],
              ),
              if (presenter.availablePinnable.isNotEmpty) ...[
                const SizedBox(height: 16),
                Text('可固定列表 / 话题', style: Theme.of(context).textTheme.labelLarge),
                const SizedBox(height: 6),
                Flexible(
                  child: ListView(
                    shrinkWrap: true,
                    children: [
                      for (final tab in presenter.availablePinnable)
                        SwitchListTile(
                          title: Text(tab.title),
                          subtitle: Text(
                            tab.kind == XHomeTabKind.list ? '列表' : '话题',
                          ),
                          value: pinnedIds.contains(tab.id),
                          onChanged: (_) => presenter.togglePinTab(tab),
                        ),
                    ],
                  ),
                ),
              ],
            ],
          ),
        );
      },
    );
  }
}
