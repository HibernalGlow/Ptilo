part of 'ptilo_quick_review_page.dart';

/// 打开限定范围（如搜索结果 / 画师作品 / 推荐批次）的快速回顾独立视图，
/// 对齐原版 CMP `QuickReviewWorkspaceSession(request)` 的上下文回顾体验。
Future<void> openPtiloScopedQuickReview(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required List<PtiloArtworkItem> works,
  required String title,
  PtiloSettingsStore? settingsStore,
  ValueChanged<PtiloArtworkItem>? onOpenDetail,
  void Function(String artistId, String artistName)? onOpenArtist,
  ValueChanged<PtiloReaderWorks>? onHandoffWorks,
}) async {
  if (works.isEmpty) return;
  final review = QuickReviewController(
    initialPreferences: controller.quickReview.preferences,
    useStackMode: controller.quickReview.useStackMode,
  );
  review.startBatch(
    works.map(controller.quickReviewKeyFor).toList(growable: false),
  );
  try {
    await Navigator.of(context).push<void>(
      MaterialPageRoute(
        builder: (routeContext) => _PtiloScopedQuickReviewRoute(
          workspaceController: controller,
          reviewController: review,
          works: works,
          title: title,
          settingsStore: settingsStore,
          onOpenDetail: onOpenDetail,
          onOpenArtist: onOpenArtist,
          onHandoffWorks: onHandoffWorks,
        ),
      ),
    );
  } finally {
    review.dispose();
  }
}

class _PtiloScopedQuickReviewRoute extends StatefulWidget {
  const _PtiloScopedQuickReviewRoute({
    required this.workspaceController,
    required this.reviewController,
    required this.works,
    required this.title,
    this.settingsStore,
    this.onOpenDetail,
    this.onOpenArtist,
    this.onHandoffWorks,
  });

  final PtiloWorkspaceController workspaceController;
  final QuickReviewController reviewController;
  final List<PtiloArtworkItem> works;
  final String title;
  final PtiloSettingsStore? settingsStore;
  final ValueChanged<PtiloArtworkItem>? onOpenDetail;
  final void Function(String artistId, String artistName)? onOpenArtist;
  final ValueChanged<PtiloReaderWorks>? onHandoffWorks;

  @override
  State<_PtiloScopedQuickReviewRoute> createState() =>
      _PtiloScopedQuickReviewRouteState();
}

class _PtiloScopedQuickReviewRouteState
    extends State<_PtiloScopedQuickReviewRoute> {
  int _index = 0;

  @override
  Widget build(BuildContext context) {
    final c = widget.workspaceController;
    return Scaffold(
      body: SafeArea(
        child: ListenableBuilder(
          listenable: c,
          builder: (context, _) => PtiloQuickReviewPage(
            artworks: widget.works,
            controller: widget.reviewController,
            currentIndex: _index,
            onAdvanceIndex: (idx) => setState(() => _index = idx),
            client: c.client,
            bookmarkCue: c.bookmarkCue,
            favoriteTags: c.favoriteTags,
            blockedTags: c.mutedTags.toSet(),
            bookmarkedIds: c.bookmarkedIds,
            keptIds: c.keptIds,
            hasAccount: c.authStatus?.authenticated ?? true,
            sourceLabel: widget.title,
            settingsStore: widget.settingsStore,
            workspaceController: c,
            enableDragFollow: c.cardDragFollow,
            onOpenDetail: (art) {
              Navigator.of(context).pop();
              widget.onOpenDetail?.call(art);
            },
            onToggleBookmark: c.toggleBookmark,
            onToggleKeep: c.toggleKeep,
            onOpenArtist: (artistId, artistName) {
              Navigator.of(context).pop();
              if (widget.onOpenArtist != null) {
                widget.onOpenArtist!(artistId, artistName);
              } else {
                c.openArtistBubble(artistId, artistName);
              }
            },
            onOpenInBubble: c.pinArtworkToBubble,
            onHandoffWorks: widget.onHandoffWorks,
            onClose: () => Navigator.of(context).pop(),
          ),
        ),
      ),
    );
  }
}
