import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// Ptilo 业务侧的共享 FlClash Glyph 适配器。
///
/// 复用从 Rossi 提炼到 `venire_design_system` 的 [AppGlyphs] / [GlyphIcon] /
/// [AnimatedGlyphIcon]，为 Ptilo 的导航、操作栏、便当设置、详情与筛选控件提供
/// 统一的「未选中描边（fill=0）↔ 选中实心（fill=1）」双态绘制能力。
abstract final class PtiloGlyphIcons {
  /// 将常见 Material [IconData] 映射到共享 FlClash [Glyph] 及其默认填充状态。
  /// 命中时返回 `(glyph, defaultFilled)`；未命中时返回 `null` 由调用方回退原生 [Icon]。
  static ({Glyph glyph, bool filled})? resolve(IconData icon) =>
      _iconDataMap[icon];

  static final Map<IconData, ({Glyph glyph, bool filled})> _iconDataMap = {
    // 导航与方向
    Icons.arrow_back_rounded: (glyph: AppGlyphs.arrowBack, filled: false),
    Icons.arrow_back: (glyph: AppGlyphs.arrowBack, filled: false),
    Icons.arrow_forward_rounded: (glyph: AppGlyphs.arrowForward, filled: false),
    Icons.arrow_upward_rounded: (glyph: AppGlyphs.arrowUp, filled: false),
    Icons.arrow_downward_rounded: (glyph: AppGlyphs.arrowDown, filled: false),
    Icons.chevron_right_rounded: (
      glyph: AppGlyphs.chevronForward,
      filled: false,
    ),
    Icons.keyboard_arrow_right_rounded: (
      glyph: AppGlyphs.chevronForward,
      filled: false,
    ),
    Icons.chevron_left_rounded: (glyph: AppGlyphs.chevronBack, filled: false),
    Icons.keyboard_arrow_left_rounded: (
      glyph: AppGlyphs.chevronBack,
      filled: false,
    ),
    Icons.keyboard_arrow_down_rounded: (
      glyph: AppGlyphs.chevronDown,
      filled: false,
    ),
    Icons.expand_more_rounded: (glyph: AppGlyphs.chevronDown, filled: false),
    Icons.keyboard_arrow_up_rounded: (glyph: AppGlyphs.chevronUp, filled: false),
    Icons.expand_less_rounded: (glyph: AppGlyphs.chevronUp, filled: false),
    Icons.home_rounded: (glyph: AppGlyphs.home, filled: true),
    Icons.home_outlined: (glyph: AppGlyphs.home, filled: false),
    Icons.vertical_align_top_rounded: (
      glyph: AppGlyphs.vAlignTop,
      filled: false,
    ),
    Icons.vertical_align_bottom_rounded: (
      glyph: AppGlyphs.vAlignBottom,
      filled: false,
    ),

    // 收藏 / 书签 / 星标 / 关注（双态）
    Icons.favorite_rounded: (glyph: AppGlyphs.heart, filled: true),
    Icons.favorite: (glyph: AppGlyphs.heart, filled: true),
    Icons.favorite_border_rounded: (glyph: AppGlyphs.heart, filled: false),
    Icons.favorite_border: (glyph: AppGlyphs.heart, filled: false),
    Icons.bookmark_rounded: (glyph: AppGlyphs.bookmark, filled: true),
    Icons.bookmark_added_rounded: (glyph: AppGlyphs.bookmark, filled: true),
    Icons.bookmark_border_rounded: (glyph: AppGlyphs.bookmark, filled: false),
    Icons.bookmark_add_outlined: (glyph: AppGlyphs.bookmark, filled: false),
    Icons.star_rounded: (glyph: AppGlyphs.star, filled: true),
    Icons.star_border_rounded: (glyph: AppGlyphs.star, filled: false),
    Icons.star_outline_rounded: (glyph: AppGlyphs.star, filled: false),
    Icons.person_rounded: (glyph: AppGlyphs.account, filled: true),
    Icons.person_outline_rounded: (glyph: AppGlyphs.account, filled: false),
    Icons.person_add_alt_1_rounded: (glyph: AppGlyphs.account, filled: false),
    Icons.people_outline_rounded: (glyph: AppGlyphs.account, filled: false),
    Icons.push_pin_rounded: (glyph: AppGlyphs.pin, filled: true),
    Icons.push_pin_outlined: (glyph: AppGlyphs.pin, filled: false),

    // 主功能与视图
    Icons.auto_awesome_rounded: (glyph: AppGlyphs.sparkle, filled: false),
    Icons.grid_view_rounded: (glyph: AppGlyphs.dashboard, filled: false),
    Icons.dashboard_rounded: (glyph: AppGlyphs.dashboard, filled: false),
    Icons.leaderboard_rounded: (glyph: AppGlyphs.leaderboard, filled: false),
    Icons.view_day_rounded: (glyph: AppGlyphs.viewAgenda, filled: false),
    Icons.view_day_outlined: (glyph: AppGlyphs.viewAgenda, filled: false),
    Icons.view_agenda_rounded: (glyph: AppGlyphs.viewAgenda, filled: false),
    Icons.view_agenda_outlined: (glyph: AppGlyphs.viewAgenda, filled: false),
    Icons.view_stream_rounded: (glyph: AppGlyphs.layoutList, filled: false),
    Icons.view_stream_outlined: (glyph: AppGlyphs.layoutList, filled: false),
    Icons.view_carousel_rounded: (glyph: AppGlyphs.columnsTwo, filled: false),
    Icons.view_sidebar_rounded: (glyph: AppGlyphs.sidebar(0), filled: false),
    Icons.search_rounded: (glyph: AppGlyphs.search, filled: false),
    Icons.search: (glyph: AppGlyphs.search, filled: false),
    Icons.search_off_rounded: (glyph: AppGlyphs.searchOff, filled: false),
    Icons.image_search_rounded: (glyph: AppGlyphs.search, filled: false),
    Icons.play_arrow_rounded: (glyph: AppGlyphs.play, filled: false),
    Icons.pause_rounded: (glyph: AppGlyphs.pause, filled: false),
    Icons.play_circle_rounded: (glyph: AppGlyphs.playCircle, filled: true),
    Icons.play_circle_outline_rounded: (
      glyph: AppGlyphs.playCircle,
      filled: false,
    ),
    Icons.skip_next_rounded: (glyph: AppGlyphs.skipNext, filled: false),
    Icons.skip_previous_rounded: (glyph: AppGlyphs.skipPrevious, filled: false),
    Icons.query_stats_rounded: (glyph: AppGlyphs.trend, filled: false),
    Icons.monitor_heart_rounded: (glyph: AppGlyphs.signalBars, filled: false),
    Icons.settings_rounded: (glyph: AppGlyphs.settings, filled: false),
    Icons.tune_rounded: (glyph: AppGlyphs.sliders, filled: false),
    Icons.hub_outlined: (glyph: AppGlyphs.connections, filled: false),
    Icons.workspaces_rounded: (glyph: AppGlyphs.apps, filled: false),
    Icons.dock_rounded: (glyph: AppGlyphs.layoutTabs, filled: false),

    // 常用操作
    Icons.close_rounded: (glyph: AppGlyphs.close, filled: false),
    Icons.close: (glyph: AppGlyphs.close, filled: false),
    Icons.add_rounded: (glyph: AppGlyphs.add, filled: false),
    Icons.remove_rounded: (glyph: AppGlyphs.remove, filled: false),
    Icons.check_rounded: (glyph: AppGlyphs.check, filled: false),
    Icons.check_circle_rounded: (glyph: AppGlyphs.checkCircle, filled: true),
    Icons.check_circle_outline_rounded: (
      glyph: AppGlyphs.checkCircle,
      filled: false,
    ),
    Icons.refresh_rounded: (glyph: AppGlyphs.refresh, filled: false),
    Icons.refresh: (glyph: AppGlyphs.refresh, filled: false),
    Icons.restart_alt_rounded: (glyph: AppGlyphs.reset, filled: false),
    Icons.restore_rounded: (glyph: AppGlyphs.reset, filled: false),
    Icons.sync_rounded: (glyph: AppGlyphs.sync, filled: false),
    Icons.cloud_sync_rounded: (glyph: AppGlyphs.cloudSync, filled: false),
    Icons.backup_rounded: (glyph: AppGlyphs.cloudSync, filled: false),
    Icons.download_rounded: (glyph: AppGlyphs.download, filled: false),
    Icons.save_alt_rounded: (glyph: AppGlyphs.download, filled: false),
    Icons.downloading_rounded: (glyph: AppGlyphs.downloading, filled: false),
    Icons.download_for_offline_rounded: (
      glyph: AppGlyphs.downloadDone,
      filled: false,
    ),
    Icons.upload_rounded: (glyph: AppGlyphs.upload, filled: false),
    Icons.edit_rounded: (glyph: AppGlyphs.edit, filled: false),
    Icons.delete_outline_rounded: (glyph: AppGlyphs.delete, filled: false),
    Icons.delete_rounded: (glyph: AppGlyphs.delete, filled: true),
    Icons.copy_rounded: (glyph: AppGlyphs.copy, filled: false),
    Icons.more_vert_rounded: (glyph: AppGlyphs.more, filled: false),
    Icons.more_horiz_rounded: (glyph: AppGlyphs.moreCircle, filled: false),
    Icons.open_in_new_rounded: (glyph: AppGlyphs.openExternal, filled: false),
    Icons.open_in_browser_rounded: (
      glyph: AppGlyphs.openExternal,
      filled: false,
    ),
    Icons.open_in_full_rounded: (glyph: AppGlyphs.openInFull, filled: false),
    Icons.fullscreen_rounded: (glyph: AppGlyphs.fullscreen, filled: false),
    Icons.fullscreen_exit_rounded: (
      glyph: AppGlyphs.fullscreenExit,
      filled: false,
    ),
    Icons.link_rounded: (glyph: AppGlyphs.link, filled: false),
    Icons.exit_to_app_rounded: (glyph: AppGlyphs.export, filled: false),

    // 内容、阅读器与系统设置
    Icons.menu_book_rounded: (glyph: AppGlyphs.openBook, filled: false),
    Icons.auto_stories_rounded: (glyph: AppGlyphs.openBook, filled: false),
    Icons.collections_bookmark_rounded: (glyph: AppGlyphs.book, filled: true),
    Icons.collections_bookmark_outlined: (glyph: AppGlyphs.book, filled: false),
    Icons.article_rounded: (glyph: AppGlyphs.article, filled: false),
    Icons.subtitles_rounded: (glyph: AppGlyphs.subtitles, filled: false),
    Icons.subtitles_off_rounded: (glyph: AppGlyphs.subtitles, filled: false),
    Icons.translate_rounded: (glyph: AppGlyphs.translate, filled: false),
    Icons.palette_rounded: (glyph: AppGlyphs.palette, filled: true),
    Icons.palette_outlined: (glyph: AppGlyphs.palette, filled: false),
    Icons.contrast_rounded: (glyph: AppGlyphs.contrast, filled: false),
    Icons.style_rounded: (glyph: AppGlyphs.paintbrush, filled: false),
    Icons.bolt_rounded: (glyph: AppGlyphs.bolt, filled: false),
    Icons.local_fire_department_rounded: (glyph: AppGlyphs.fire, filled: false),
    Icons.public_rounded: (glyph: AppGlyphs.globe, filled: false),
    Icons.network_check_rounded: (glyph: AppGlyphs.networkCheck, filled: false),
    Icons.storage_rounded: (glyph: AppGlyphs.storage, filled: false),
    Icons.folder_rounded: (glyph: AppGlyphs.folder, filled: false),
    Icons.folder_open_rounded: (glyph: AppGlyphs.folder, filled: false),
    Icons.inventory_2_rounded: (glyph: AppGlyphs.box, filled: false),
    Icons.layers_rounded: (glyph: AppGlyphs.layers, filled: false),
    Icons.history_rounded: (glyph: AppGlyphs.history, filled: false),
    Icons.history: (glyph: AppGlyphs.history, filled: false),
    Icons.watch_later_rounded: (glyph: AppGlyphs.clock, filled: true),
    Icons.watch_later_outlined: (glyph: AppGlyphs.clock, filled: false),
    Icons.schedule_rounded: (glyph: AppGlyphs.clock, filled: false),
    Icons.picture_in_picture_alt_rounded: (glyph: AppGlyphs.pip, filled: false),
    Icons.sell_outlined: (glyph: AppGlyphs.sell, filled: false),
    Icons.tag_rounded: (glyph: AppGlyphs.sell, filled: false),
    Icons.label_rounded: (glyph: AppGlyphs.sell, filled: true),
    Icons.label_outline_rounded: (glyph: AppGlyphs.sell, filled: false),
    Icons.interests_rounded: (glyph: AppGlyphs.category, filled: false),
    Icons.gavel_rounded: (glyph: AppGlyphs.gavel, filled: false),
    Icons.block_rounded: (glyph: AppGlyphs.block, filled: false),
    Icons.verified_user_rounded: (glyph: AppGlyphs.shield, filled: true),
    Icons.verified_user_outlined: (glyph: AppGlyphs.shield, filled: false),
    Icons.shield_outlined: (glyph: AppGlyphs.shield, filled: false),
    Icons.lock_rounded: (glyph: AppGlyphs.lock, filled: true),
    Icons.lock_open_rounded: (glyph: AppGlyphs.lockOpen, filled: false),
    Icons.visibility_rounded: (glyph: AppGlyphs.eye, filled: true),
    Icons.visibility_outlined: (glyph: AppGlyphs.eye, filled: false),
    Icons.visibility_off_rounded: (glyph: AppGlyphs.eyeOff, filled: false),
    Icons.visibility_off_outlined: (glyph: AppGlyphs.eyeOff, filled: false),
    Icons.notifications_active_rounded: (glyph: AppGlyphs.bell, filled: true),
    Icons.notifications_outlined: (glyph: AppGlyphs.bell, filled: false),
    Icons.notifications_off_outlined: (glyph: AppGlyphs.bellOff, filled: false),
    Icons.bug_report_rounded: (glyph: AppGlyphs.bug, filled: false),
    Icons.error_outline_rounded: (glyph: AppGlyphs.error, filled: false),
    Icons.info_outline_rounded: (glyph: AppGlyphs.info, filled: false),
    Icons.warning_amber_rounded: (glyph: AppGlyphs.warning, filled: false),
    Icons.speed_rounded: (glyph: AppGlyphs.speed, filled: false),
    Icons.touch_app_rounded: (glyph: AppGlyphs.touch, filled: false),
    Icons.gesture_rounded: (glyph: AppGlyphs.gesture, filled: false),
    Icons.mouse_rounded: (glyph: AppGlyphs.mouse, filled: false),
    Icons.photo_library_rounded: (glyph: AppGlyphs.photos, filled: false),
    Icons.image_rounded: (glyph: AppGlyphs.photos, filled: false),
    Icons.center_focus_strong_rounded: (glyph: AppGlyphs.locate, filled: false),
    Icons.compare_rounded: (glyph: AppGlyphs.flip, filled: false),
    Icons.compare_arrows_rounded: (glyph: AppGlyphs.resize, filled: false),
    Icons.merge_type_rounded: (glyph: AppGlyphs.split, filled: false),
    Icons.vibration_rounded: (glyph: AppGlyphs.motion, filled: false),
    Icons.dark_mode_rounded: (glyph: AppGlyphs.moon, filled: true),
    Icons.light_mode_rounded: (glyph: AppGlyphs.sun, filled: false),
    Icons.brightness_auto_rounded: (
      glyph: AppGlyphs.brightnessAuto,
      filled: false,
    ),
    Icons.sort_rounded: (glyph: AppGlyphs.sort, filled: false),
    Icons.filter_list_rounded: (glyph: AppGlyphs.sliders, filled: false),
    Icons.key_rounded: (glyph: AppGlyphs.key, filled: false),
    Icons.language_rounded: (glyph: AppGlyphs.language, filled: false),
    Icons.keyboard_rounded: (glyph: AppGlyphs.keyboard, filled: false),
    Icons.calendar_today_rounded: (glyph: AppGlyphs.calendar, filled: false),
    Icons.comment_rounded: (glyph: AppGlyphs.comment, filled: false),
    Icons.send_rounded: (glyph: AppGlyphs.send, filled: false),
    Icons.wifi_rounded: (glyph: AppGlyphs.wifi, filled: false),
    Icons.wifi_off_rounded: (glyph: AppGlyphs.wifiOff, filled: false),
    Icons.memory_rounded: (glyph: AppGlyphs.memory, filled: false),
    Icons.devices_rounded: (glyph: AppGlyphs.devices, filled: false),
    Icons.cleaning_services_rounded: (glyph: AppGlyphs.broom, filled: false),
    Icons.archive_rounded: (glyph: AppGlyphs.archive, filled: false),
    Icons.science_rounded: (glyph: AppGlyphs.science, filled: false),
    Icons.rocket_launch_rounded: (glyph: AppGlyphs.rocket, filled: false),
    Icons.sports_esports_rounded: (glyph: AppGlyphs.gamepad, filled: false),
    Icons.casino_rounded: (glyph: AppGlyphs.dice, filled: false),
    Icons.explore_rounded: (glyph: AppGlyphs.compass, filled: false),
    Icons.emoji_events_rounded: (glyph: AppGlyphs.trophy, filled: false),
  };
}

/// Ptilo 通用双态图标组件：优先渲染共享 FlClash [GlyphIcon] / [AnimatedGlyphIcon]，
/// 支持未选中描边（`filled: false`）与选中填充（`filled: true`）两种状态；
/// 若传入未收录的 [IconData]，平滑回退原生 [Icon]。
class PtiloGlyphIcon extends StatelessWidget {
  const PtiloGlyphIcon(
    this.glyph, {
    super.key,
    this.filled = false,
    this.animated = false,
    this.size,
    this.color,
  }) : iconData = null;

  const PtiloGlyphIcon.fromIconData(
    this.iconData, {
    super.key,
    this.filled,
    this.animated = false,
    this.size,
    this.color,
  }) : glyph = null;

  final Glyph? glyph;
  final IconData? iconData;
  final bool? filled;
  final bool animated;
  final double? size;
  final Color? color;

  @override
  Widget build(BuildContext context) {
    final resolvedColor = color ?? IconTheme.of(context).color;
    final resolvedSize = size ?? IconTheme.of(context).size;

    final Glyph? effectiveGlyph;
    final bool effectiveFilled;
    if (glyph != null) {
      effectiveGlyph = glyph;
      effectiveFilled = filled ?? false;
    } else if (iconData != null) {
      final mapped = PtiloGlyphIcons.resolve(iconData!);
      if (mapped == null) {
        return Icon(iconData, size: resolvedSize, color: resolvedColor);
      }
      effectiveGlyph = mapped.glyph;
      effectiveFilled = filled ?? mapped.filled;
    } else {
      return const SizedBox.shrink();
    }

    if (animated && context.venireMotionTier.enableAnimatedGlyphs) {
      return AnimatedGlyphIcon(
        effectiveGlyph!,
        filled: effectiveFilled,
        size: resolvedSize,
        color: resolvedColor,
      );
    }
    return GlyphIcon(
      effectiveGlyph!,
      fill: effectiveFilled ? 1.0 : 0.0,
      size: resolvedSize,
      color: resolvedColor,
    );
  }
}
