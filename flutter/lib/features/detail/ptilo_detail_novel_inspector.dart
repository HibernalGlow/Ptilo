import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'translation/ptilo_detail_translation_scope.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_cards.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻 CMP `NovelInspectorPane`（48a 悬浮居中 / 48b 圆顶展开 · Desktop & Mobile）：
/// - 桌面端双列 Bento（左 56%：主信息卡+右侧封面+开始阅读大胶囊+标签卡+简介卡；右 44%：作品评论卡）；
/// - 移动端单列 Bento + 顶部「作者·推荐 >」「✦ 封面 ⌃」「阅读」快捷条。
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
  final ValueChanged<String> onTapTag;
  final VoidCallback onToggleBookmark;
  final VoidCallback? onPinToBubble;
  final VoidCallback onClose;
  final int textLength;
  final List<PtiloIllustComment> comments;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final isBookmarked = controller.bookmarkedIds.contains(novel.id);
    final isFollowed = controller.followedArtistIds.contains(novel.artistId);
    final caption = novel.caption.trim().isNotEmpty
        ? ptiloDetailPlainCaption(novel.caption)
        : '傍晚六点的防波堤，风声穿过旧灯塔。';

    final heroCard = DetailBentoSurface(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      PtiloDetailTranslationScope.display(context, novel.title),
                      style: Theme.of(context).textTheme.titleLarge
                          ?.copyWith(fontWeight: FontWeight.w800),
                    ),
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 8,
                      runSpacing: 6,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        const PtiloDetailTranslateAction(),
                        GestureDetector(
                          onTap: onOpenArtist,
                          child: Container(
                            padding: const EdgeInsets.fromLTRB(4, 4, 10, 4),
                            decoration: BoxDecoration(
                              color: scheme.surfaceContainerHigh,
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                Container(
                                  width: 22,
                                  height: 22,
                                  decoration: BoxDecoration(
                                    color: scheme.primaryContainer,
                                    borderRadius: BorderRadius.circular(8),
                                  ),
                                  alignment: Alignment.center,
                                  child: Text(
                                    novel.artistName.isNotEmpty
                                        ? novel.artistName.characters.first
                                        : '作',
                                    style: Theme.of(context)
                                        .textTheme
                                        .labelSmall
                                        ?.copyWith(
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
                                    style: Theme.of(context)
                                        .textTheme
                                        .labelLarge
                                        ?.copyWith(
                                          color: scheme.primary,
                                          fontWeight: FontWeight.w600,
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
                        Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 10,
                            vertical: 5,
                          ),
                          decoration: BoxDecoration(
                            color: isFollowed
                                ? scheme.tertiaryContainer
                                : scheme.surfaceContainerHigh,
                            borderRadius: BorderRadius.circular(999),
                          ),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Text(
                                isFollowed ? '已关注' : '+ 关注',
                                style: Theme.of(context).textTheme.labelMedium
                                    ?.copyWith(
                                      color: isFollowed
                                          ? scheme.onTertiaryContainer
                                          : scheme.onSurface,
                                      fontWeight: FontWeight.w600,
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
                      ],
                    ),
                    if ((novel.seriesTitle ?? '').isNotEmpty) ...[
                      const SizedBox(height: 8),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 5,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.tertiaryContainer.withValues(
                            alpha: 0.72,
                          ),
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Text(
                              '系列 · 《${novel.seriesTitle}》',
                              style: Theme.of(context).textTheme.labelMedium
                                  ?.copyWith(
                                    color: scheme.onTertiaryContainer,
                                    fontWeight: FontWeight.w600,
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
                    ],
                    const SizedBox(height: 10),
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
                  ],
                ),
              ),
              const SizedBox(width: 12),
              // 右侧封面小卡 + 底部「⌃ 封面」胶囊
              SizedBox(
                width: 84,
                height: 112,
                child: Material(
                  color: const Color(0xFFBFE9EE),
                  borderRadius: BorderRadius.circular(16),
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
                          decoration: BoxDecoration(
                            color: Colors.black.withValues(alpha: 0.56),
                            borderRadius: BorderRadius.circular(999),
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
            ],
          ),
          const SizedBox(height: 14),
          Row(
            children: [
              Expanded(
                child: SizedBox(
                  height: 40,
                  child: FilledButton.icon(
                    key: const ValueKey('ptilo_novel_start_reading_btn'),
                    onPressed: onStartReading,
                    style: FilledButton.styleFrom(shape: const StadiumBorder()),
                    icon: const Icon(Icons.menu_book_rounded, size: 17),
                    label: const Text('开始阅读'),
                  ),
                ),
              ),
              const SizedBox(width: 8),
              IconButton.filledTonal(
                onPressed: onToggleBookmark,
                icon: Icon(
                  isBookmarked
                      ? Icons.favorite_rounded
                      : Icons.favorite_border_rounded,
                  size: 18,
                ),
              ),
              const SizedBox(width: 6),
              IconButton.filledTonal(
                onPressed: onStartReading,
                icon: const Icon(Icons.public_rounded, size: 18),
              ),
              const SizedBox(width: 6),
              IconButton.filledTonal(
                key: const ValueKey('ptilo_novel_pin_bubble_btn'),
                tooltip: '挂入阅读气泡栏',
                onPressed: onPinToBubble ?? onStartReading,
                icon: const Icon(
                  Icons.picture_in_picture_alt_rounded,
                  size: 18,
                ),
              ),
            ],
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
            style: Theme.of(context).textTheme.bodyMedium,
          ),
        ],
      ),
    );

    final commentsCard = PtiloDetailCommentsBentoCard(
      comments: comments,
      onOpenAll: () {},
    );

    final isPhoneDome =
        isPhone && presentationStyle == PtiloDetailPresentationStyle.domeSheet;

    final scrollBody = SingleChildScrollView(
      padding: const EdgeInsets.fromLTRB(14, 14, 14, 20),
      child: isPhone
          ? Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                PtiloDetailQuickStripRow(
                  showDragHandle: false,
                  onOpenArtist: onOpenArtist,
                  onOpenReader: onStartReading,
                ),
                const SizedBox(height: 10),
                heroCard,
                const SizedBox(height: 10),
                tagsCard,
                const SizedBox(height: 10),
                commentsCard,
                const SizedBox(height: 10),
                captionCard,
              ],
            )
          : Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Expanded(
                  flex: 56,
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      heroCard,
                      const SizedBox(height: 10),
                      tagsCard,
                      const SizedBox(height: 10),
                      captionCard,
                    ],
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(flex: 44, child: commentsCard),
              ],
            ),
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
                  decoration: BoxDecoration(
                    color: scheme.outlineVariant.withValues(alpha: 0.6),
                    borderRadius: BorderRadius.circular(999),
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
