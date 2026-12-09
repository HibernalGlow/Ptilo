import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'translation/ptilo_detail_translation_scope.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_cards.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻 CMP `NovelInspectorPane`（48a 悬浮居中 / 48b 圆顶展开 · Desktop & Mobile）：
/// - 桌面端双列 Bento（左 56%：主信息卡+右侧封面+开始阅读大胶囊+标签卡+简介卡；右 44%：作品评论卡）；
/// - 移动端单列 Bento + 顶部「作者·推荐 >」「✦ 封面 ⌃」「阅读」快捷条；
/// - 接入全局 `venire_shapes` 超椭圆与 Expressive 形变容器，并完整打通作者、关注、系列与评论交互。
class PtiloNovelInspectorPane extends StatelessWidget {
  const PtiloNovelInspectorPane({
    super.key,
    required this.novel,
    required this.controller,
    required this.presentationStyle,
    required this.sidebarSide,
    required this.isPhone,
    required this.onChangeStyle,
    required this.onStartReading,
    required this.onOpenArtist,
    this.onOpenSeries,
    this.onToggleFollow,
    this.onOpenFullComments,
    this.onOpenCommentUser,
    required this.onTapTag,
    required this.onToggleBookmark,
    this.onPinToBubble,
    required this.onClose,
    this.textLength = 12400,
    this.comments = const [],
  });

  final PtiloArtworkItem novel;
  final PtiloWorkspaceController controller;
  final PtiloDetailPresentationStyle presentationStyle;
  final PtiloDetailSidebarSide sidebarSide;
  final bool isPhone;
  final void Function(PtiloDetailPresentationStyle, PtiloDetailSidebarSide)
  onChangeStyle;
  final VoidCallback onStartReading;
  final VoidCallback onOpenArtist;
  final VoidCallback? onOpenSeries;
  final VoidCallback? onToggleFollow;
  final VoidCallback? onOpenFullComments;
  final void Function(int userId, String userName)? onOpenCommentUser;
  final ValueChanged<String> onTapTag;
  final VoidCallback onToggleBookmark;
  final VoidCallback? onPinToBubble;
  final VoidCallback onClose;
  final int textLength;
  final List<PtiloIllustComment> comments;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final isBookmarked = controller.bookmarkedIds.contains(novel.id);
    final isFollowed = controller.followedArtistIds.contains(novel.artistId);
    final caption = novel.caption.trim().isNotEmpty
        ? ptiloDetailPlainCaption(novel.caption)
        : '傍晚六点的防波堤，风声穿过旧灯塔。';
    final seriesTitle = (novel.seriesTitle ?? '').trim();

    final heroCard = DetailBentoSurface(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              // 左侧封面小卡 + 底部「⌃ 封面」胶囊（超椭圆）；标题占剩余宽度，避免被挤成逐字换行
              SizedBox(
                width: 72,
                height: 96,
                child: Material(
                  color: const Color(0xFFBFE9EE),
                  shape: VenireShapeTokens.all(18),
                  clipBehavior: Clip.antiAlias,
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      if (novel.previewUrl.isNotEmpty)
                        PtiloAsyncImage(
                          url: novel.previewUrl,
                          client: controller.client,
                          fit: BoxFit.cover,
                          fallbackTopColor: const Color(0xFFBFE9EE),
                          fallbackBottomColor: const Color(0xFFAAD7D3),
                        ),
                      Align(
                        alignment: Alignment.bottomCenter,
                        child: Container(
                          margin: const EdgeInsets.only(bottom: 6),
                          padding: const EdgeInsets.symmetric(
                            horizontal: 8,
                            vertical: 2,
                          ),
                          decoration: ShapeDecoration(
                            color: Colors.black.withValues(alpha: 0.56),
                            shape: VenireShapeTokens.pill(),
                          ),
                          child: const Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Icon(
                                Icons.keyboard_arrow_up_rounded,
                                size: 12,
                                color: Colors.white,
                              ),
                              SizedBox(width: 2),
                              Text(
                                '封面',
                                style: TextStyle(
                                  color: Colors.white,
                                  fontSize: 10,
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Text(
                  PtiloDetailTranslationScope.display(context, novel.title),
                  maxLines: 3,
                  overflow: TextOverflow.ellipsis,
                  style: textTheme.titleLarge?.copyWith(
                    fontWeight: FontWeight.w800,
                    height: 1.25,
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 10),
          Wrap(
            spacing: 8,
            runSpacing: 6,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              const PtiloDetailTranslateAction(),
              Material(
                color: scheme.surfaceContainerHigh,
                shape: VenireShapeTokens.pill(),
                clipBehavior: Clip.antiAlias,
                child: InkWell(
                  key: const ValueKey('ptilo_novel_artist_btn'),
                  onTap: onOpenArtist,
                  child: Padding(
                    padding: const EdgeInsets.fromLTRB(4, 4, 10, 4),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        VenireShapedBox(
                          surface: VenireShapeSurface.avatar,
                          salt: 1,
                          width: 24,
                          height: 24,
                          color: scheme.primaryContainer,
                          child: Text(
                            novel.artistName.isNotEmpty
                                ? novel.artistName.characters.first
                                : '作',
                            style: textTheme.labelSmall?.copyWith(
                              color: scheme.onPrimaryContainer,
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                        ),
                        const SizedBox(width: 6),
                        Flexible(
                          child: Text(
                            PtiloDetailTranslationScope.display(
                              context,
                              novel.artistName.trim(),
                              separator: ' / ',
                            ),
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: textTheme.labelLarge?.copyWith(
                              color: scheme.primary,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ),
                        Icon(
                          Icons.chevron_right_rounded,
                          size: 15,
                          color: scheme.onSurfaceVariant,
                        ),
                      ],
                    ),
                  ),
                ),
              ),
              Material(
                color: isFollowed
                    ? scheme.tertiaryContainer
                    : scheme.surfaceContainerHigh,
                shape: VenireShapeTokens.pill(),
                clipBehavior: Clip.antiAlias,
                child: InkWell(
                  key: const ValueKey('ptilo_novel_follow_btn'),
                  onTap: onToggleFollow,
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 11,
                      vertical: 6,
                    ),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(
                          isFollowed ? '已关注' : '+ 关注',
                          style: textTheme.labelMedium?.copyWith(
                            color: isFollowed
                                ? scheme.onTertiaryContainer
                                : scheme.onSurface,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        if (isFollowed) ...[
                          const SizedBox(width: 3),
                          Icon(
                            Icons.check_rounded,
                            size: 13,
                            color: scheme.onTertiaryContainer,
                          ),
                        ],
                      ],
                    ),
                  ),
                ),
              ),
            ],
          ),
          if (seriesTitle.isNotEmpty) ...[
            const SizedBox(height: 8),
            Align(
              alignment: Alignment.centerLeft,
              child: Material(
                color: scheme.tertiaryContainer.withValues(alpha: 0.82),
                shape: VenireShapeTokens.pill(),
                clipBehavior: Clip.antiAlias,
                child: InkWell(
                  key: const ValueKey('ptilo_novel_series_btn'),
                  onTap: onOpenSeries,
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 11,
                      vertical: 6,
                    ),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Icon(
                          Icons.collections_bookmark_rounded,
                          size: 14,
                          color: scheme.onTertiaryContainer,
                        ),
                        const SizedBox(width: 5),
                        Flexible(
                          child: Text(
                            '系列 · 《$seriesTitle》',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: textTheme.labelMedium?.copyWith(
                              color: scheme.onTertiaryContainer,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ),
                        const SizedBox(width: 3),
                        Icon(
                          Icons.chevron_right_rounded,
                          size: 14,
                          color: scheme.onTertiaryContainer,
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ],
          const SizedBox(height: 8),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              DetailMiniPill(label: '$textLength 字'),
              DetailMiniPill(
                label: '收藏 ${novel.bookmarkCount}',
                highlighted: true,
              ),
              DetailMiniPill(label: '#${novel.id}'),
            ],
          ),
          const SizedBox(height: 14),
          LayoutBuilder(
            builder: (context, actionBox) {
              final startReadingButton = SizedBox(
                height: 42,
                child: FilledButton.icon(
                  key: const ValueKey('ptilo_novel_start_reading_btn'),
                  onPressed: onStartReading,
                  style: FilledButton.styleFrom(
                    shape: VenireShapeTokens.pill(),
                    padding: const EdgeInsets.symmetric(horizontal: 14),
                    minimumSize: const Size(0, 42),
                  ),
                  icon: const Icon(Icons.menu_book_rounded, size: 17),
                  label: const Text(
                    '开始阅读',
                    maxLines: 1,
                    softWrap: false,
                    overflow: TextOverflow.ellipsis,
                  ),
                ),
              );
              final secondaryButtons = [
                VenireShapedButton(
                  surface: VenireShapeSurface.mediaAccent,
                  salt: 1,
                  size: 40,
                  tooltip: isBookmarked ? '取消收藏' : '收藏小说',
                  backgroundColor: isBookmarked
                      ? scheme.primaryContainer
                      : scheme.surfaceContainerHigh,
                  foregroundColor: isBookmarked
                      ? scheme.onPrimaryContainer
                      : scheme.onSurfaceVariant,
                  onPressed: onToggleBookmark,
                  icon: Icon(
                    isBookmarked
                        ? Icons.favorite_rounded
                        : Icons.favorite_border_rounded,
                    size: 18,
                  ),
                ),
                const SizedBox(width: 6),
                VenireShapedButton(
                  surface: VenireShapeSurface.mediaAccent,
                  salt: 2,
                  size: 40,
                  tooltip: '打开阅读器',
                  backgroundColor: scheme.surfaceContainerHigh,
                  foregroundColor: scheme.onSurfaceVariant,
                  onPressed: onStartReading,
                  icon: const Icon(Icons.public_rounded, size: 18),
                ),
                const SizedBox(width: 6),
                VenireShapedButton(
                  key: const ValueKey('ptilo_novel_pin_bubble_btn'),
                  surface: VenireShapeSurface.mediaAccent,
                  salt: 3,
                  size: 40,
                  tooltip: '挂入阅读气泡栏',
                  backgroundColor: scheme.surfaceContainerHigh,
                  foregroundColor: scheme.onSurfaceVariant,
                  onPressed: onPinToBubble ?? onStartReading,
                  icon: const Icon(
                    Icons.picture_in_picture_alt_rounded,
                    size: 18,
                  ),
                ),
              ];
              // 次级按钮固定占约 140dp；低于 320dp 时主按钮独占一行，防止文字被挤成竖排
              if (actionBox.maxWidth < 320) {
                return Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    startReadingButton,
                    const SizedBox(height: 8),
                    Row(children: secondaryButtons),
                  ],
                );
              }
              return Row(
                children: [
                  Expanded(child: startReadingButton),
                  const SizedBox(width: 8),
                  ...secondaryButtons,
                ],
              );
            },
          ),
        ],
      ),
    );

    final tagsCard = PtiloDetailTagsBentoCard(
      title: '标签',
      tags: novel.tags,
      onTapTag: onTapTag,
    );

    final captionCard = DetailBentoSurface(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          DetailBentoSectionHeader(
            title: '简介',
            trailing: [DetailMiniPill(label: '${caption.length} 字')],
          ),
          const SizedBox(height: 8),
          Text(
            PtiloDetailTranslationScope.display(context, caption),
            style: textTheme.bodyMedium,
          ),
        ],
      ),
    );

    final commentsCard = PtiloDetailCommentsBentoCard(
      comments: comments,
      onOpenAll: onOpenFullComments ?? () {},
      onOpenUser: onOpenCommentUser,
      client: controller.client,
    );

    final isPhoneDome =
        isPhone && presentationStyle == PtiloDetailPresentationStyle.domeSheet;

    final scrollBody = LayoutBuilder(
      builder: (context, constraints) {
        final useTwoColumns = !isPhone && constraints.maxWidth >= 640;
        return SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(14, 14, 14, 20),
          child: useTwoColumns
              ? Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    // 左列只放主信息卡，右列依次堆叠标签/简介/评论，评论卡不再独占一列留白
                    Expanded(flex: 50, child: heroCard),
                    const SizedBox(width: 12),
                    Expanded(
                      flex: 50,
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          tagsCard,
                          const SizedBox(height: 10),
                          captionCard,
                          const SizedBox(height: 10),
                          commentsCard,
                        ],
                      ),
                    ),
                  ],
                )
              : Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    if (isPhone) ...[
                      PtiloDetailQuickStripRow(
                        showDragHandle: false,
                        onOpenArtist: onOpenArtist,
                        onOpenReader: onStartReading,
                      ),
                      const SizedBox(height: 10),
                    ],
                    heroCard,
                    const SizedBox(height: 10),
                    tagsCard,
                    const SizedBox(height: 10),
                    commentsCard,
                    const SizedBox(height: 10),
                    captionCard,
                  ],
                ),
        );
      },
    );

    if (isPhoneDome) {
      return VenireHoverRevealOverlay(
        key: const ValueKey('ptilo_novel_inspector_pane'),
        overlayKey: const ValueKey('ptilo_detail_stacked_hover_back_overlay'),
        triggerHeight: 88,
        alignment: Alignment.topLeft,
        padding: const EdgeInsets.all(12),
        hiddenOffset: const Offset(-0.12, 0),
        overlay: VenireHoverBackPill(
          key: const ValueKey('ptilo_detail_canvas_hover_back_btn'),
          label: context.t.ptilo.back,
          onTap: onClose,
        ),
        child: Column(
          children: [
            Padding(
              padding: const EdgeInsets.only(top: 10, bottom: 2),
              child: Center(
                child: Container(
                  width: 34,
                  height: 4,
                  decoration: ShapeDecoration(
                    color: scheme.outlineVariant.withValues(alpha: 0.6),
                    shape: VenireShapeTokens.pill(),
                  ),
                ),
              ),
            ),
            Expanded(child: scrollBody),
          ],
        ),
      );
    }

    return VenireHoverRevealOverlay(
      key: const ValueKey('ptilo_novel_inspector_pane'),
      overlayKey: const ValueKey('ptilo_detail_pane_header_hover_overlay'),
      triggerHeight: 88,
      alwaysVisible: isPhone,
      alignment: Alignment.topCenter,
      padding: const EdgeInsets.fromLTRB(10, 10, 10, 0),
      hiddenOffset: const Offset(0, -0.22),
      overlay: PtiloDetailPaneHeaderBar(
        title: '小说详情',
        presentationStyle: presentationStyle,
        sidebarSide: sidebarSide,
        sidebarPinned: false,
        onChangeStyle: onChangeStyle,
        onPinToBubble: onPinToBubble,
        onClose: onClose,
        isNovel: true,
      ),
      child: scrollBody,
    );
  }
}
