import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';

import '../../../core/ptilo_async_image.dart';
import '../../../core/ptilo_x_client.dart';
import '../presenter/x_user_presenter.dart';
import 'x_post_card.dart';

/// X 用户资料页通过完整公共资料工作区展示 X 资料与动态。
class XUserProfileView extends StatefulWidget {
  const XUserProfileView({
    super.key,
    required this.client,
    this.coreClient,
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
  late final XUserPresenter _presenter;

  @override
  void initState() {
    super.initState();
    _presenter = XUserPresenter(
      client: widget.client,
      userId: widget.userId,
      handle: widget.handle,
      initialUser: widget.initialUser,
    )..loadProfile();
  }

  @override
  void dispose() {
    _presenter.dispose();
    super.dispose();
  }

  Glyph _tabGlyph(String tabId) => switch (tabId) {
    'posts' => AppGlyphs.viewAgenda,
    'replies' => AppGlyphs.comment,
    'media' => AppGlyphs.photos,
    'likes' => AppGlyphs.heart,
    'highlights' => AppGlyphs.star,
    _ => AppGlyphs.sparkle,
  };

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final topInset = VenireWindowChromeScope.topInsetOf(context);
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

        return VenireCreatorProfileWorkspace(
          topInset: topInset,
          loading: _presenter.loading,
          topBar: Padding(
            padding: const EdgeInsets.fromLTRB(12, 6, 12, 4),
            child: Row(
              children: [
                IconButton.filledTonal(
                  tooltip: MaterialLocalizations.of(context).backButtonTooltip,
                  onPressed:
                      widget.onBack ?? () => Navigator.of(context).maybePop(),
                  icon: const GlyphIcon(AppGlyphs.arrowBack, size: 18),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    handle.isNotEmpty ? '$name · @$handle' : name,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: tt.titleMedium?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ),
                VenireMoreMenuButton(
                  itemsBuilder: (_) => [
                    VenireMoreMenuItem(
                      icon: muting
                          ? Icons.volume_up_outlined
                          : Icons.volume_off_outlined,
                      label: muting ? '取消屏蔽' : '屏蔽该用户',
                      onPressed: _presenter.toggleMute,
                    ),
                    VenireMoreMenuItem(
                      icon: Icons.block_rounded,
                      label: blocking ? '取消拉黑' : '拉黑该用户',
                      onPressed: _presenter.toggleBlock,
                    ),
                  ],
                ),
              ],
            ),
          ),
          profileHeader: hero,
          profileActions:
              _presenter.activeTab == 'media' &&
                  widget.onHandoffPosts != null &&
                  timeline != null
              ? ListenableBuilder(
                  listenable: timeline,
                  builder: (context, _) {
                    final mediaPosts = timeline.items
                        .where(_hasMedia)
                        .toList(growable: false);
                    if (mediaPosts.isEmpty) return const SizedBox.shrink();
                    return Align(
                      alignment: Alignment.centerRight,
                      child: Padding(
                        padding: const EdgeInsets.fromLTRB(12, 4, 12, 4),
                        child: IconButton.filledTonal(
                          key: const ValueKey('x_profile_handoff_media'),
                          tooltip: context.t.ptilo.reader_handoff_artist,
                          onPressed: () => widget.onHandoffPosts!(
                            _presenter.resolvedUserId,
                            name,
                            mediaPosts,
                            timeline.nextCursor,
                          ),
                          icon: const GlyphIcon(AppGlyphs.book, size: 18),
                        ),
                      ),
                    );
                  },
                )
              : null,
          tabs: Padding(
            padding: const EdgeInsets.fromLTRB(12, 4, 12, 8),
            child: Align(
              alignment: Alignment.centerLeft,
              child: SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                child: ConnectedButtonGroup.singleSelect<String>(
                  key: const ValueKey('x_user_profile_tabs'),
                  size: ConnectedButtonSize.s,
                  height: 36,
                  selected: _presenter.activeTab,
                  options: [
                    for (final tab in XUserPresenter.profileTabs)
                      ConnectedButtonOption<String>(
                        value: tab.$1,
                        icon: GlyphIcon(
                          _tabGlyph(tab.$1),
                          fill: _presenter.activeTab == tab.$1 ? 1.0 : 0.0,
                          size: 16,
                        ),
                        label: Text(tab.$2),
                      ),
                  ],
                  onChanged: _presenter.selectTab,
                ),
              ),
            ),
          ),
          content: timeline == null
              ? const Center(child: Text('暂无内容'))
              : ListenableBuilder(
                  listenable: timeline,
                  builder: (context, _) {
                    if (timeline.loading && timeline.items.isEmpty) {
                      return const Center(child: CircularProgressIndicator());
                    }
                    if (timeline.items.isEmpty) {
                      return Center(
                        child: Text(
                          '该栏目暂无帖子',
                          style: tt.bodyMedium?.copyWith(
                            color: cs.onSurfaceVariant,
                          ),
                        ),
                      );
                    }
                    return ListView.separated(
                      padding: EdgeInsets.fromLTRB(
                        12,
                        4,
                        12,
                        widget.bottomPadding,
                      ),
                      itemCount:
                          timeline.items.length + (timeline.hasMore ? 1 : 0),
                      separatorBuilder: (_, _) => const SizedBox(height: 8),
                      itemBuilder: (context, index) {
                        if (index >= timeline.items.length) {
                          return Center(
                            child: OutlinedButton(
                              onPressed: timeline.loading
                                  ? null
                                  : timeline.loadMore,
                              child: Text(timeline.loading ? '加载中...' : '加载更多'),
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
                          onTapPost: () => widget.onOpenPost?.call(post),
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
