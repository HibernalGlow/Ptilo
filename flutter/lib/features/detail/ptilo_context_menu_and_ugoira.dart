import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_media_player/venire_media_player.dart'
    show AnimationProgressBar;

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:flutter/semantics.dart';
import 'package:flutter/services.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_tag_action_menu.dart';

/// 1:1 对齐原版 `contextmenu/` 场景右键菜单（含 `PtiloTagMenuClickable.jvm.kt` / `34e12cc2e` 策略）：
/// - 使用 `HitTestBehavior.opaque` + 防重入保护拦截右键事件，避免标签胶囊嵌套在作品卡片或详情画布内时，
///   一次右键向上冒泡同时触发两层上下文菜单；
/// - 额外绑定 `Shift + F10` 键盘快捷键与 `CustomSemanticsAction` 无障碍动作，
///   保证桌面键盘与读屏用户拥有与鼠标右键完全等价的菜单触发入口。
class PtiloSceneContextMenuRegion extends StatefulWidget {
  const PtiloSceneContextMenuRegion({
    super.key,
    required this.title,
    required this.bookmarked,
    required this.isKept,
    required this.onToggleBookmark,
    this.onToggleKeep,
    this.onOpenEmojiReaction,
    this.onTouchEmojiReaction,
    required this.onOpenArtist,
    this.onQuickDownload,
    this.artworkId,
    this.isWatchLater = false,
    this.onOpenDetail,
    this.onOpenInRossi,
    this.onToggleWatchLater,
    this.onCopyLink,
    this.onMuteWork,
    this.onScrollToTop,
    this.onOpenInBubble,
    this.onShowMenu,
    required this.child,
  });

  final String title;
  final bool bookmarked;
  final bool isKept;
  final VoidCallback onToggleBookmark;
  final VoidCallback? onToggleKeep;
  final VoidCallback? onOpenEmojiReaction;
  final ValueChanged<Offset>? onTouchEmojiReaction;
  final VoidCallback onOpenArtist;
  final VoidCallback? onQuickDownload;
  final String? artworkId;
  final bool isWatchLater;
  final VoidCallback? onOpenDetail;
  final VoidCallback? onOpenInRossi;
  final VoidCallback? onToggleWatchLater;
  final VoidCallback? onCopyLink;
  final VoidCallback? onMuteWork;
  final VoidCallback? onScrollToTop;

  /// 在气泡中打开（插画/漫画进画师悬浮气泡、小说进阅读气泡）；为空不显示。
  final VoidCallback? onOpenInBubble;
  final Future<void> Function(Offset? anchor)? onShowMenu;
  final Widget child;

  @override
  State<PtiloSceneContextMenuRegion> createState() =>
      _PtiloSceneContextMenuRegionState();
}

class _PtiloSceneContextMenuRegionState
    extends State<PtiloSceneContextMenuRegion> {
  Future<void> _showMenu(
    BuildContext context,
    Offset globalPos, {
    bool fromTouch = false,
  }) async {
    // 与标签菜单共用全局防重入闸门：最内层命中优先，绝不双重弹出。
    final navBox =
        Navigator.maybeOf(context)?.context.findRenderObject() as RenderBox?;
    final localAnchor = navBox != null
        ? navBox.globalToLocal(globalPos) & const Size(1, 1)
        : globalPos & const Size(1, 1);

    await PtiloContextMenuGuard.runExclusive(() async {
      final customMenu = widget.onShowMenu;
      if (customMenu != null) return customMenu(fromTouch ? null : globalPos);
      final resolvedUrl =
          (widget.artworkId != null && widget.artworkId!.isNotEmpty)
          ? 'https://www.pixiv.net/artworks/${widget.artworkId}'
          : null;
      await showVenireAnchoredMenu(
        context: context,
        anchorOf: () => localAnchor,
        placement: PopupPlacement.belowPoint,
        items: [
          if (widget.onScrollToTop != null)
            VenireMoreMenuItem(
              icon: Icons.vertical_align_top_rounded,
              label: t.ptilo.back_to_top,
              onPressed: widget.onScrollToTop,
            ),
          if (widget.onOpenDetail != null)
            VenireMoreMenuItem(
              icon: Icons.open_in_new_rounded,
              label: '查看详情',
              onPressed: widget.onOpenDetail,
            ),
          if (widget.onOpenInRossi != null)
            VenireMoreMenuItem(
              key: const ValueKey('ptilo_ctx_open_in_rossi'),
              leading: const GlyphIcon(AppGlyphs.openBook, size: 18),
              label: '移交 Rossi 阅读器',
              onPressed: widget.onOpenInRossi,
            ),
          if (widget.onOpenInBubble != null)
            VenireMoreMenuItem(
              key: const ValueKey('ptilo_ctx_open_in_bubble'),
              icon: Icons.bubble_chart_outlined,
              label: t.ptilo.open_in_bubble,
              onPressed: widget.onOpenInBubble,
            ),
          VenireMoreMenuItem(
            icon: widget.bookmarked
                ? Icons.favorite_rounded
                : Icons.favorite_border_rounded,
            label: widget.bookmarked
                ? t.ptilo.remove_bookmark
                : t.ptilo.add_to_bookmarks,
            onPressed: widget.onToggleBookmark,
          ),
          if (widget.onToggleKeep != null)
            VenireMoreMenuItem(
              icon: widget.isKept
                  ? Icons.inventory_2_rounded
                  : Icons.inventory_2_outlined,
              label: widget.isKept
                  ? t.ptilo.remove_from_local_keep
                  : t.ptilo.add_to_local_keep,
              onPressed: widget.onToggleKeep,
            ),
          if (widget.onOpenEmojiReaction != null)
            VenireMoreMenuItem(
              key: const ValueKey('ptilo_ctx_emoji_reaction'),
              icon: Icons.add_reaction_outlined,
              label: t.ptilo.reaction_menu_action,
              onPressed: fromTouch && widget.onTouchEmojiReaction != null
                  ? () => widget.onTouchEmojiReaction!(globalPos)
                  : widget.onOpenEmojiReaction,
            ),
          if (widget.onToggleWatchLater != null)
            VenireMoreMenuItem(
              icon: widget.isWatchLater
                  ? Icons.watch_later_rounded
                  : Icons.watch_later_outlined,
              label: widget.isWatchLater
                  ? t.ptilo.added_to_watch_later
                  : t.ptilo.watch_later,
              onPressed: widget.onToggleWatchLater,
            ),
          VenireMoreMenuItem(
            icon: Icons.person_outline_rounded,
            label: t.ptilo.open_artist_workspace,
            onPressed: widget.onOpenArtist,
          ),
          if (widget.onQuickDownload != null)
            VenireMoreMenuItem(
              icon: Icons.download_rounded,
              label: t.ptilo.download_original,
              dividerBefore: true,
              onPressed: widget.onQuickDownload,
            ),
          if (widget.onCopyLink != null || resolvedUrl != null)
            VenireMoreMenuItem(
              icon: Icons.link_rounded,
              label: '复制作品链接',
              onPressed:
                  widget.onCopyLink ??
                  () => Clipboard.setData(ClipboardData(text: resolvedUrl!)),
            ),
          if (widget.onMuteWork != null)
            VenireMoreMenuItem(
              icon: Icons.visibility_off_rounded,
              label: '屏蔽该作品',
              dividerBefore: true,
              onPressed: widget.onMuteWork,
            ),
        ],
      );
    });
  }

  void _showMenuAtWidgetCenter(BuildContext context) {
    final box = context.findRenderObject() as RenderBox?;
    if (box == null || !box.hasSize) return;
    final center = box.localToGlobal(box.size.center(Offset.zero));
    _showMenu(context, center);
  }

  @override
  Widget build(BuildContext context) {
    return CallbackShortcuts(
      bindings: {
        const SingleActivator(LogicalKeyboardKey.f10, shift: true): () =>
            _showMenuAtWidgetCenter(context),
      },
      child: Semantics(
        customSemanticsActions: {
          CustomSemanticsAction(label: t.ptilo.open_context_menu): () =>
              _showMenuAtWidgetCenter(context),
        },
        child: GestureDetector(
          key: ValueKey('ptilo_context_menu_${widget.title.hashCode}'),
          behavior: HitTestBehavior.opaque,
          onSecondaryTapDown: (d) => _showMenu(context, d.globalPosition),
          onLongPressStart: (d) =>
              _showMenu(context, d.globalPosition, fromTouch: true),
          child: widget.child,
        ),
      ),
    );
  }
}

/// 1:1 对齐原版 `ugoira/UgoiraControlsOverlay.kt`：动图播放/暂停、倍速与帧进度控制条。
class PtiloUgoiraControlsOverlay extends StatefulWidget {
  const PtiloUgoiraControlsOverlay({
    super.key,
    required this.frameCount,
    required this.onFrameChanged,
    this.playing = true,
    this.onPlayingChanged,
    this.currentFrame,
    this.onSpeedChanged,
    this.overlay = true,
    this.speed,
  });

  final int frameCount;
  final ValueChanged<int> onFrameChanged;
  final bool playing;
  final ValueChanged<bool>? onPlayingChanged;
  final int? currentFrame;
  final bool overlay;
  final double? speed;
  final ValueChanged<double>? onSpeedChanged;

  @override
  State<PtiloUgoiraControlsOverlay> createState() =>
      _PtiloUgoiraControlsOverlayState();
}

class _PtiloUgoiraControlsOverlayState
    extends State<PtiloUgoiraControlsOverlay> {
  late bool _playing = widget.playing;
  double _speed = 1.0;
  int _frame = 0;

  @override
  Widget build(BuildContext context) {
    final playing = widget.onPlayingChanged == null ? _playing : widget.playing;
    final speed = widget.speed ?? _speed;
    return AnimationProgressBar(
      key: const ValueKey('ptilo_ugoira_controls_overlay'),
      toggleKey: const ValueKey('ptilo_detail_ugoira_play_pause'),
      counterKey: const ValueKey('ptilo_detail_ugoira_frame_counter'),
      sliderKey: const ValueKey('ptilo_detail_ugoira_slider'),
      speedKey: const ValueKey('ptilo_detail_ugoira_speed_btn'),
      frameCount: widget.frameCount,
      frame: widget.currentFrame ?? _frame,
      playing: playing,
      overlay: widget.overlay,
      speed: speed,
      onToggle: () {
        if (widget.onPlayingChanged == null) {
          setState(() => _playing = !playing);
        }
        widget.onPlayingChanged?.call(!playing);
      },
      onChangeSpeed: () {
        final next = speed >= 2 ? 0.5 : speed + 0.5;
        if (widget.speed == null) setState(() => _speed = next);
        widget.onSpeedChanged?.call(next);
      },
      onSeek: (next) {
        if (widget.currentFrame == null) setState(() => _frame = next);
        widget.onFrameChanged(next);
      },
    );
  }
}
