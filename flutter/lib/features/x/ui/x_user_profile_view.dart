import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import '../../../core/ptilo_async_image.dart';
import '../../../core/ptilo_x_client.dart';
import '../../../shell/ptilo_top_bar.dart';
import '../../../shell/ptilo_top_bar_config.dart';
import '../../../shell/ptilo_top_bar_host.dart';
import '../../../workspace/ptilo_card_settings_scope.dart';
import '../../detail/ptilo_action_controls.dart';
import '../../settings/ptilo_settings_store.dart';
import '../presenter/x_user_presenter.dart';
import '../x_strings.dart';
import 'x_post_card.dart';

/// X 用户资料页通过完整公共资料工作区展示 X 资料与动态，
/// 接入 [PtiloTopBarPageHost] 顶部工作区自定义宿主并复用 [VenireProfileHeroBanner]。
class XUserProfileView extends StatefulWidget {
  const XUserProfileView({
    super.key,
    required this.client,
    this.coreClient,
    this.settingsStore,
    this.embedded = false,
    this.userId,
    this.handle,
    this.initialUser,
    this.onBack,
    this.bottomPadding = 24,
    this.onOpenPost,
    this.onStartDm,
    this.onHandoffPosts,
  });

  final PtiloXClient client;
  final PtiloCoreClient? coreClient;
  final PtiloSettingsStore? settingsStore;
  final bool embedded;
  final String? userId;
  final String? handle;
  final PtiloXPayload? initialUser;
  final VoidCallback? onBack;
  final double bottomPadding;
  final void Function(PtiloXPayload post)? onOpenPost;
  final void Function(String userId, String title)? onStartDm;
  final void Function(
    String userId,
    String title,
    List<PtiloXPayload> posts,
    String? cursor,
  )?
  onHandoffPosts;

  @override
  State<XUserProfileView> createState() => _XUserProfileViewState();
}

class _XUserProfileViewState extends State<XUserProfileView> {
  late XUserPresenter _presenter;

  @override
  void initState() {
    super.initState();
    _presenter = _createPresenter()..loadProfile();
  }

  @override
  void didUpdateWidget(covariant XUserProfileView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.userId != widget.userId ||
        oldWidget.handle != widget.handle ||
        oldWidget.client != widget.client) {
      _presenter.dispose();
      _presenter = _createPresenter()..loadProfile();
    }
  }

  XUserPresenter _createPresenter() => XUserPresenter(
    client: widget.client,
    userId: widget.userId,
    handle: widget.handle,
    initialUser: widget.initialUser,
  );

  @override
  void dispose() {
    _presenter.dispose();
    super.dispose();
  }

  Glyph _tabGlyph(String tabId) => switch (tabId) {
    'tweets' || 'posts' => AppGlyphs.viewAgenda,
    'replies' => AppGlyphs.comment,
    'media' => AppGlyphs.photos,
    'likes' => AppGlyphs.heart,
    'highlights' => AppGlyphs.star,
    'articles' => AppGlyphs.article,
    'reposts' => AppGlyphs.refresh,
    _ => AppGlyphs.sparkle,
  };

  Widget _buildErrorBanner(
    BuildContext context,
    String code, {
    required VoidCallback onRetry,
  }) {
    final cs = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final msg = xStrings(context).errorForCode(code);
    return Padding(
      padding: const EdgeInsets.fromLTRB(12, 8, 12, 4),
      child: Material(
        key: const ValueKey('x_user_profile_error_banner'),
        color: cs.errorContainer,
        borderRadius: BorderRadius.circular(14),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
          child: Row(
            children: [
              Icon(
                Icons.error_outline_rounded,
                size: 18,
                color: cs.onErrorContainer,
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  msg,
                  style: tt.bodySmall?.copyWith(color: cs.onErrorContainer),
                ),
              ),
              const SizedBox(width: 8),
              TextButton(
                onPressed: onRetry,
                child: Text(
                  context.t.ptilo.retry,
                  style: TextStyle(color: cs.onErrorContainer),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final isEmbedded =
        widget.embedded ||
        VenireViewportScope.inSwimlaneOf(context) ||
        WorkspaceStageScope.maybeOf(context) != null;
    final topInset = isEmbedded
        ? 0.0
        : VenireWindowChromeScope.topInsetOf(context);
    final resolvedSettingsStore =
        widget.settingsStore ?? PtiloCardSettingsScope.storeOf(context);

    return ListenableBuilder(
      listenable: _presenter,
      builder: (context, _) {
        final user = _presenter.user;
        final timeline = _presenter.activeTimeline;
        final name =
            user?['name']?.toString() ??
            user?['handle']?.toString() ??
            widget.handle ??
            '用户主页';
        final handle = user?['handle']?.toString() ?? widget.handle ?? '';
        final avatarUrl =
            (user?['profileImageUrl'] ?? user?['avatarUrl'])
                ?.toString()
                .trim() ??
            '';
        final bannerUrl =
            (user?['profileBannerUrl'] ?? user?['bannerUrl'])
                ?.toString()
                .trim() ??
            '';
        final bio = user?['description']?.toString().trim() ?? '';
        final verified = user?['verified'] == true;
        final following = user?['following'] == true;
        final blocking = user?['blocking'] == true;
        final muting = user?['muting'] == true;
        final followingCount = user?['followingCount'] ?? 0;
        final followersCount = user?['followersCount'] ?? 0;
        final statusesCount = user?['statusesCount'] ?? 0;
        final headerTitle = handle.isNotEmpty ? '$name · @$handle' : name;

        final hero = VenireProfileHeroBanner(
          key: const ValueKey('x_user_hero_banner'),
          name: name,
          subtitle: handle.isNotEmpty ? '@$handle' : null,
          bio: bio,
          hasRealBackdrop: bannerUrl.isNotEmpty,
          backdrop: bannerUrl.isNotEmpty
              ? PtiloAsyncImage(
                  url: bannerUrl,
                  client: widget.coreClient,
                  fit: BoxFit.cover,
                  isThumbnail: true,
                  decodeLogicalWidth: 1080,
                )
              : null,
          avatar: PtiloAvatarImage(
            url: avatarUrl,
            name: name,
            client: widget.coreClient,
            size: 54,
          ),
          badge: verified
              ? Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 6,
                    vertical: 2,
                  ),
                  decoration: BoxDecoration(
                    color: cs.primaryContainer,
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: GlyphIcon(
                    AppGlyphs.checkCircle,
                    fill: 1.0,
                    size: 13,
                    color: cs.onPrimaryContainer,
                  ),
                )
              : null,
          metrics: [
            VenireProfileMetric(label: '正在关注 $followingCount'),
            VenireProfileMetric(
              label: '关注者 $followersCount',
              highlighted: true,
            ),
            VenireProfileMetric(label: '帖子 $statusesCount'),
          ],
          actions: [
            if (_presenter.activeTab == 'media' &&
                widget.onHandoffPosts != null &&
                timeline != null)
              ListenableBuilder(
                listenable: timeline,
                builder: (context, _) {
                  final mediaPosts = timeline.items
                      .where(_hasMedia)
                      .toList(growable: false);
                  if (mediaPosts.isEmpty) return const SizedBox.shrink();
                  return IconButton.filledTonal(
                    key: const ValueKey('x_profile_handoff_media'),
                    tooltip: context.t.ptilo.reader_handoff_artist,
                    onPressed: () => widget.onHandoffPosts!(
                      _presenter.resolvedUserId,
                      name,
                      mediaPosts,
                      timeline.nextCursor,
                    ),
                    icon: const GlyphIcon(AppGlyphs.book, size: 17),
                  );
                },
              ),
            if (widget.onStartDm != null &&
                _presenter.resolvedUserId.isNotEmpty)
              IconButton.filledTonal(
                tooltip: '发送私信',
                onPressed: () =>
                    widget.onStartDm!(_presenter.resolvedUserId, name),
                icon: const GlyphIcon(AppGlyphs.comment, size: 17),
              ),
            FilledButton.tonalIcon(
              key: const ValueKey('x_user_follow_btn'),
              style: FilledButton.styleFrom(
                shape: const StadiumBorder(),
                visualDensity: VisualDensity.compact,
                backgroundColor: following
                    ? cs.surfaceContainerHighest
                    : cs.primaryContainer,
                foregroundColor: following
                    ? cs.onSurface
                    : cs.onPrimaryContainer,
              ),
              onPressed: _presenter.toggleFollow,
              icon: GlyphIcon(
                following ? AppGlyphs.check : AppGlyphs.personAdd,
                size: 15,
              ),
              label: Text(following ? '已关注' : '关注'),
            ),
          ],
        );

        final tabs = <PtiloHeaderTabOption<String>>[
          for (final tab in XUserPresenter.profileTabs)
            PtiloHeaderTabOption<String>(
              key: ValueKey('x_user_tab_${tab.$1}'),
              value: tab.$1,
              label: tab.$2,
              iconBuilder: (selected) => GlyphIcon(
                _tabGlyph(tab.$1),
                fill: selected ? 1.0 : 0.0,
                size: 16,
              ),
            ),
        ];

        final pageActions = <PtiloHeaderActionSpec>[
          PtiloHeaderActionSpec(
            id: 'refresh',
            key: const ValueKey('x_user_refresh_btn'),
            label: '刷新',
            tooltip: '刷新资料与动态',
            icon: const GlyphIcon(AppGlyphs.refresh, size: 17),
            onPressed: () {
              _presenter.loadProfile();
              timeline?.refresh();
            },
          ),
          PtiloHeaderActionSpec(
            id: 'mute',
            label: muting ? '取消屏蔽' : '屏蔽该用户',
            tooltip: muting ? '取消屏蔽' : '屏蔽该用户',
            selected: muting,
            icon: Icon(
              muting ? Icons.volume_up_outlined : Icons.volume_off_outlined,
              size: 17,
            ),
            defaultPlacement: PtiloHeaderItemPlacement.overflow,
            onPressed: _presenter.toggleMute,
          ),
          PtiloHeaderActionSpec(
            id: 'block',
            label: blocking ? '取消拉黑' : '拉黑该用户',
            tooltip: blocking ? '取消拉黑' : '拉黑该用户',
            selected: blocking,
            icon: const Icon(Icons.block_rounded, size: 17),
            defaultPlacement: PtiloHeaderItemPlacement.overflow,
            onPressed: _presenter.toggleBlock,
          ),
        ];

        return VenireCreatorProfileWorkspace(
          topInset: topInset,
          safeArea: !isEmbedded,
          loading: _presenter.loading,
          topBar: Padding(
            padding: const EdgeInsets.fromLTRB(12, 6, 12, 4),
            child: PtiloTopBarPageHost<String>(
              key: const ValueKey('x_user_profile_top_bar_host'),
              pageId: PtiloTopBarPageIds.artist,
              settingsStore: resolvedSettingsStore,
              pageTitle: name,
              brandTitle: headerTitle,
              showBackButton: true,
              onBack: widget.onBack ?? () => Navigator.of(context).maybePop(),
              desktopLeading: Text(
                headerTitle,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: tt.titleMedium?.copyWith(fontWeight: FontWeight.w800),
              ),
              tabs: tabs,
              selectedTab: _presenter.activeTab,
              onTabChanged: _presenter.selectTab,
              pageActionSpecs: pageActions,
              tabHeight: kPtiloCompactConnectedTabHeight,
              actionHeight: kPtiloCompactConnectedTabHeight,
              actionSize: ConnectedButtonSize.xs,
            ),
          ),
          tabs: const SizedBox.shrink(),
          content: timeline == null
              ? CustomScrollView(
                  slivers: [
                    SliverToBoxAdapter(child: hero),
                    if (_presenter.loading)
                      const SliverFillRemaining(
                        hasScrollBody: false,
                        child: Center(child: CircularProgressIndicator()),
                      )
                    else if (_presenter.errorCode != null)
                      SliverFillRemaining(
                        hasScrollBody: false,
                        child: Center(
                          child: Padding(
                            padding: const EdgeInsets.all(24),
                            child: Column(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                Text(
                                  xStrings(context)
                                      .errorForCode(_presenter.errorCode!),
                                  key: const ValueKey('x_user_profile_error'),
                                  textAlign: TextAlign.center,
                                  style: tt.bodyMedium?.copyWith(
                                    color: cs.error,
                                  ),
                                ),
                                const SizedBox(height: 12),
                                FilledButton.tonal(
                                  key: const ValueKey('x_user_profile_retry'),
                                  onPressed: _presenter.loadProfile,
                                  child: Text(context.t.ptilo.retry),
                                ),
                              ],
                            ),
                          ),
                        ),
                      )
                    else
                      const SliverFillRemaining(
                        hasScrollBody: false,
                        child: Center(child: Text('暂无内容')),
                      ),
                  ],
                )
              : ListenableBuilder(
                  listenable: timeline,
                  builder: (context, _) {
                    return CustomScrollView(
                      slivers: [
                        SliverToBoxAdapter(child: hero),
                        if (_presenter.errorCode != null)
                          SliverToBoxAdapter(
                            child: _buildErrorBanner(
                              context,
                              _presenter.errorCode!,
                              onRetry: _presenter.loadProfile,
                            ),
                          ),
                        if (timeline.loading && timeline.items.isEmpty)
                          const SliverFillRemaining(
                            hasScrollBody: false,
                            child: Center(child: CircularProgressIndicator()),
                          )
                        else if (timeline.items.isEmpty &&
                            timeline.errorCode != null)
                          SliverFillRemaining(
                            hasScrollBody: false,
                            child: Center(
                              child: Padding(
                                padding: const EdgeInsets.all(24),
                                child: Column(
                                  mainAxisSize: MainAxisSize.min,
                                  children: [
                                    Text(
                                      xStrings(context)
                                          .errorForCode(timeline.errorCode!),
                                      key: const ValueKey(
                                        'x_user_timeline_error',
                                      ),
                                      textAlign: TextAlign.center,
                                      style: tt.bodyMedium?.copyWith(
                                        color: cs.error,
                                      ),
                                    ),
                                    const SizedBox(height: 12),
                                    FilledButton.tonal(
                                      key: const ValueKey(
                                        'x_user_timeline_retry',
                                      ),
                                      onPressed: () {
                                        if (_presenter.user == null) {
                                          _presenter.loadProfile();
                                        }
                                        timeline.refresh();
                                      },
                                      child: Text(context.t.ptilo.retry),
                                    ),
                                  ],
                                ),
                              ),
                            ),
                          )
                        else if (timeline.items.isEmpty)
                          SliverFillRemaining(
                            hasScrollBody: false,
                            child: Center(
                              child: Text(
                                '该栏目暂无帖子',
                                style: tt.bodyMedium?.copyWith(
                                  color: cs.onSurfaceVariant,
                                ),
                              ),
                            ),
                          )
                        else
                          SliverPadding(
                            padding: EdgeInsets.fromLTRB(
                              12,
                              8,
                              12,
                              widget.bottomPadding,
                            ),
                            sliver: SliverList.separated(
                              itemCount:
                                  timeline.items.length +
                                  (timeline.hasMore ? 1 : 0),
                              separatorBuilder: (_, _) =>
                                  const SizedBox(height: 8),
                              itemBuilder: (context, index) {
                                if (index >= timeline.items.length) {
                                  return Center(
                                    child: OutlinedButton(
                                      onPressed: timeline.loading
                                          ? null
                                          : timeline.loadMore,
                                      child: Text(
                                        timeline.loading ? '加载中...' : '加载更多',
                                      ),
                                    ),
                                  );
                                }
                                final post = timeline.items[index];
                                final id = post['id']?.toString() ?? '';
                                return XPostCard(
                                  post: post,
                                  coreClient: widget.coreClient,
                                  liked: post['favorited'] == true,
                                  retweeted: post['retweeted'] == true,
                                  bookmarked: post['bookmarked'] == true,
                                  onTapPost: () =>
                                      widget.onOpenPost?.call(post),
                                  onLike: id.isEmpty
                                      ? null
                                      : () => timeline.toggleLike(
                                          id,
                                          post['favorited'] == true,
                                        ),
                                  onRetweet: id.isEmpty
                                      ? null
                                      : () => timeline.toggleRetweet(
                                          id,
                                          post['retweeted'] == true,
                                        ),
                                  onBookmark: id.isEmpty
                                      ? null
                                      : () => timeline.toggleBookmark(
                                          id,
                                          post['bookmarked'] == true,
                                        ),
                                );
                              },
                            ),
                          ),
                      ],
                    );
                  },
                ),
        );
      },
    );
  }

  bool _hasMedia(PtiloXPayload post) {
    final media = post['media'];
    if (media is List && media.whereType<Map>().isNotEmpty) return true;
    final urls = post['mediaUrls'];
    return urls is List &&
        urls.whereType<String>().any((url) => url.trim().isNotEmpty);
  }
}
