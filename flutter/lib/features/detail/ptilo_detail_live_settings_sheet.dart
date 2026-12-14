import 'package:flutter/material.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_media_player/venire_media_player.dart';

import 'package:ptilo_flutter/features/detail/ptilo_danmaku_overlay.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_module_order_editor.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_spatial_dock.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';
import 'package:ptilo_flutter/features/detail/ptilo_ugoira_settings.dart';
import 'package:ptilo_flutter/features/detail/ptilo_image_load_frame_settings_card.dart';
import 'package:ptilo_flutter/features/detail/ptilo_side_detail_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_media_preferences.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_customizer.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

import 'ptilo_detail_tabs_l10n.dart';

part 'ptilo_detail_toolbar_preview.dart';

/// 打开「作品详情页与工具区」统一自定义面板：
/// - 参考顶部功能区自定义（`PtiloTopBarCustomizer`），支持「全局默认」与按上下文
///   （推荐 / 动态 / 快速回顾 / 画师页 / 发现 / 搜索 / 榜单 / 收藏）独立覆盖；
/// - 整合展开方式（左/右侧栏、悬浮居中、圆顶展开）、固定/悬浮、侧栏宽度、
///   图片下方工具区按钮排序与显示/更多/隐藏、按钮形态与画布弹幕；
/// - 每项调整均实时持久化至 `PtiloSettingsStore`，后方真实详情页与上方预览舞台同步更新。
Future<void> showPtiloDetailLiveSettingsSheet(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required PtiloSettingsStore settingsStore,
  String? contextId,
  PtiloDetailPresentationStyle? presentationStyle,
  PtiloDetailSidebarSide? sidebarSide,
  void Function(PtiloDetailPresentationStyle, PtiloDetailSidebarSide)?
  onChangeStyle,
}) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    detents: const [0.68, 0.94],
    builder: (ctx, scrollController) => _PtiloDetailLiveSettingsBody(
      controller: controller,
      settingsStore: settingsStore,
      initialContextId: contextId,
      onChangeStyle: onChangeStyle,
      scrollController: scrollController,
    ),
  );
}

enum _DetailLayoutChoice {
  sideLeft,
  sideRight,
  floatingCenter,
  domeSheet;

  String get label => switch (this) {
    sideLeft => '左侧栏',
    sideRight => '右侧栏',
    floatingCenter => '悬浮居中',
    domeSheet => '圆顶展开',
  };

  IconData get icon => switch (this) {
    sideLeft => Icons.dock_rounded,
    sideRight => Icons.view_sidebar_rounded,
    floatingCenter => Icons.picture_in_picture_alt_rounded,
    domeSheet => Icons.vertical_align_top_rounded,
  };

  (PtiloDetailPresentationStyle, PtiloDetailSidebarSide) get pair =>
      switch (this) {
        sideLeft => (
          PtiloDetailPresentationStyle.sidePanel,
          PtiloDetailSidebarSide.left,
        ),
        sideRight => (
          PtiloDetailPresentationStyle.sidePanel,
          PtiloDetailSidebarSide.right,
        ),
        floatingCenter => (
          PtiloDetailPresentationStyle.floatingCenter,
          PtiloDetailSidebarSide.right,
        ),
        domeSheet => (
          PtiloDetailPresentationStyle.domeSheet,
          PtiloDetailSidebarSide.right,
        ),
      };

  static _DetailLayoutChoice fromConfig(PtiloDetailZoneConfig cfg) =>
      switch (cfg.presentationStyle) {
        PtiloDetailPresentationStyle.sidePanel =>
          cfg.sidebarSide == PtiloDetailSidebarSide.left ? sideLeft : sideRight,
        PtiloDetailPresentationStyle.floatingCenter => floatingCenter,
        PtiloDetailPresentationStyle.domeSheet => domeSheet,
      };
}

class _PtiloDetailLiveSettingsBody extends StatefulWidget {
  const _PtiloDetailLiveSettingsBody({
    required this.controller,
    required this.settingsStore,
    required this.initialContextId,
    required this.onChangeStyle,
    required this.scrollController,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final String? initialContextId;
  final void Function(PtiloDetailPresentationStyle, PtiloDetailSidebarSide)?
  onChangeStyle;
  final ScrollController? scrollController;

  @override
  State<_PtiloDetailLiveSettingsBody> createState() =>
      _PtiloDetailLiveSettingsBodyState();
}

class _PtiloDetailLiveSettingsBodyState
    extends State<_PtiloDetailLiveSettingsBody> {
  /// `null` 表示编辑「全局默认」，非空表示编辑对应上下文 ID。
  String? _selectedContextId;

  @override
  void initState() {
    super.initState();
    _selectedContextId = widget.initialContextId;
  }

  void _mutateConfig(
    PtiloDetailCustomization current,
    PtiloDetailZoneConfig Function(PtiloDetailZoneConfig cfg) transform,
  ) {
    final ctxId = _selectedContextId;
    final next = ctxId == null
        ? current.withDefault(transform(current.defaultConfig))
        : current.withContextOverride(
            ctxId,
            transform(current.resolveForContext(ctxId)),
          );
    savePtiloDetailCustomization(widget.settingsStore, next);
    if (widget.onChangeStyle != null) {
      final effectiveId =
          widget.initialContextId ?? PtiloDetailContextIds.other;
      final resolved = next.resolveForContext(effectiveId);
      widget.onChangeStyle!(resolved.presentationStyle, resolved.sidebarSide);
    }
  }

  void _setToolbarRules(
    PtiloDetailCustomization current,
    List<PtiloHeaderItemRule> next,
  ) {
    _mutateConfig(current, (cfg) => cfg.copyWith(toolbarActions: next));
  }

  IconData _iconForAction(String id) => switch (id) {
    PtiloDetailToolbarActionIds.pin => Icons.push_pin_rounded,
    PtiloDetailToolbarActionIds.bubble => Icons.bubble_chart_outlined,
    PtiloDetailToolbarActionIds.layout => Icons.view_sidebar_rounded,
    PtiloDetailToolbarActionIds.danmaku => Icons.subtitles_rounded,
    PtiloDetailToolbarActionIds.close => Icons.close_rounded,
    PtiloDetailToolbarActionIds.customize => Icons.dock_rounded,
    _ => Icons.circle_outlined,
  };

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    return VenireExpressiveThemeBridge(
      child: ListenableBuilder(
        listenable: Listenable.merge([widget.settingsStore, widget.controller]),
        builder: (context, _) {
          final customization = loadPtiloDetailCustomization(
            widget.settingsStore,
          );
          final ctxId = _selectedContextId;
          final isGlobal = ctxId == null;
          final isOverridden = !isGlobal && customization.hasOverride(ctxId);
          final cfg = isGlobal
              ? customization.defaultConfig
              : customization.resolveForContext(ctxId);
          final rules = cfg.normalizedToolbarRules();
          final layoutChoice = _DetailLayoutChoice.fromConfig(cfg);
          final danmaku = PtiloDanmakuConfig.fromStore(widget.settingsStore);
          final danmakuActive = danmaku.enabled && danmaku.showInDetail;

          return Material(
            key: const ValueKey('ptilo_detail_live_settings_sheet'),
            color: ptiloSettingsPaneBackground(scheme),
            child: ListView(
              controller: widget.scrollController,
              padding: const EdgeInsets.fromLTRB(18, 12, 18, 36),
              children: [
                // 标题栏
                Row(
                  children: [
                    M3EShapeContainer(
                      kind: M3EShapeKind.cookie9Sided,
                      width: 34,
                      height: 34,
                      color: scheme.primaryContainer,
                      child: GlyphIcon(
                        AppGlyphs.layoutTabs,
                        size: 17,
                        color: scheme.onPrimaryContainer,
                      ),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            ptiloL10n(
                              context,
                              '自定义详情页与工具区',
                              'Customize Detail Layout & Toolbar',
                            ),
                            style: tt.titleMedium?.copyWith(
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          Text(
                            ptiloL10n(
                              context,
                              '支持全局默认与按场景独立覆盖，修改即时持久化生效',
                              'Global default + per-context overrides, persisted immediately',
                            ),
                            style: tt.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    M3EIconButton(
                      variant: M3EIconButtonVariant.tonal,
                      size: M3EIconButtonSize.sm,
                      shape: M3EIconButtonShapeVariant.round,
                      onPressed: () => Navigator.of(context).pop(),
                      icon: const GlyphIcon(AppGlyphs.close, size: 18),
                      tooltip: ptiloL10n(context, '完成', 'Done'),
                    ),
                  ],
                ),
                const SizedBox(height: 12),

                // 作用域切换（全局默认 + 各页面/工作区上下文）
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  child: Row(
                    children: [
                      VenireAnimatedPill(
                        key: const ValueKey('detail_scope_global'),
                        label: ptiloL10n(context, '全局默认', 'Global Default'),
                        selected: isGlobal,
                        onTap: () => setState(() => _selectedContextId = null),
                      ),
                      for (final id in PtiloDetailContextIds.all) ...[
                        const SizedBox(width: 6),
                        VenireAnimatedPill(
                          key: ValueKey('detail_scope_$id'),
                          label: customization.hasOverride(id)
                              ? '${PtiloDetailContextIds.labelOf(id)} · 独立'
                              : PtiloDetailContextIds.labelOf(id),
                          selected: ctxId == id,
                          onTap: () => setState(() => _selectedContextId = id),
                        ),
                      ],
                    ],
                  ),
                ),
                const SizedBox(height: 10),

                // 上下文继承 / 独立覆盖状态提示条
                if (!isGlobal)
                  Container(
                    margin: const EdgeInsets.only(bottom: 10),
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 8,
                    ),
                    decoration: BoxDecoration(
                      color: isOverridden
                          ? scheme.primaryContainer.withValues(alpha: 0.45)
                          : scheme.surfaceContainerHigh,
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Row(
                      children: [
                        VenireAutoGlyphIcon.fromIconData(
                          isOverridden
                              ? Icons.layers_rounded
                              : Icons.link_rounded,
                          size: 16,
                          color: isOverridden
                              ? scheme.primary
                              : scheme.onSurfaceVariant,
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          child: Text(
                            isOverridden
                                ? '「${PtiloDetailContextIds.labelOf(ctxId)}」已启用独立覆盖'
                                : '「${PtiloDetailContextIds.labelOf(ctxId)}」当前继承全局默认，修改任意项将自动独立覆盖',
                            maxLines: 2,
                            overflow: TextOverflow.ellipsis,
                            style: tt.labelMedium?.copyWith(
                              color: isOverridden
                                  ? scheme.onSurface
                                  : scheme.onSurfaceVariant,
                            ),
                          ),
                        ),
                        if (isOverridden)
                          TextButton(
                            key: const ValueKey(
                              'detail_scope_clear_override_btn',
                            ),
                            style: TextButton.styleFrom(
                              visualDensity: VisualDensity.compact,
                              padding: const EdgeInsets.symmetric(
                                horizontal: 8,
                              ),
                            ),
                            onPressed: () {
                              final next = customization.clearContextOverride(
                                ctxId,
                              );
                              savePtiloDetailCustomization(
                                widget.settingsStore,
                                next,
                              );
                            },
                            child: const Text('恢复跟随默认'),
                          ),
                      ],
                    ),
                  ),

                // 1. 实时联动预览舞台
                VenirePreviewStage(
                  key: const ValueKey('detail_live_settings_preview'),
                  title: ptiloL10n(
                    context,
                    '详情页与工具区实时预览',
                    'Live Detail & Toolbar Preview',
                  ),
                  subtitle:
                      '${layoutChoice.label}'
                      '${cfg.presentationStyle == PtiloDetailPresentationStyle.sidePanel ? (cfg.sidebarPinned ? ' · 固定 ${cfg.sidebarWidth.round()}dp' : ' · 悬浮 ${cfg.sidebarWidth.round()}dp') : ' · 左上角悬停返回'}',
                  icon: Icons.visibility_rounded,
                  stageMinHeight: 132,
                  showTestHint: false,
                  stage: _LiveDetailToolbarPreview(
                    config: cfg,
                    danmaku: danmaku,
                    enabledSources: widget.controller.danmakuSources,
                    imageLoadFrame: loadPtiloImageLoadFrameConfig(
                      widget.settingsStore,
                    ),
                  ),
                  actions: [
                    TextButton.icon(
                      key: const ValueKey('detail_live_preset_restore'),
                      onPressed: () {
                        if (isGlobal) {
                          savePtiloDetailCustomization(
                            widget.settingsStore,
                            customization.withDefault(
                              PtiloDetailZoneConfig.globalDefault,
                            ),
                          );
                          widget.settingsStore.setValues({
                            kPtiloDetailImageLoadFrameEnabledKey: true,
                            kPtiloDetailImageLoadFrameStyleKey: 'auto',
                            kPtiloDetailImageLoadFrameCenterIndicatorKey: true,
                            kPtiloDetailImageLoadFrameIndicatorStyleKey:
                                encodePtiloImageLoadIndicatorStyle(
                                  const VenireImageLoadFrameConfig()
                                      .indicatorStyle,
                                ),
                            kPtiloDetailImageLoadFrameShowPercentageKey: true,
                            kPtiloDetailImageWheelHorizontalScrollKey: true,
                            kPtiloDetailSwipeSwitchArtworkKey: false,
                          });
                        } else {
                          savePtiloDetailCustomization(
                            widget.settingsStore,
                            customization.clearContextOverride(ctxId),
                          );
                        }
                      },
                      icon: const GlyphIcon(AppGlyphs.reset, size: 15),
                      label: Text(
                        isGlobal
                            ? ptiloL10n(context, '重置全局默认', 'Reset Default')
                            : ptiloL10n(context, '恢复跟随默认', 'Follow Default'),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 14),

                // 2. 图片加载边框动画（直接联动上方实时预览画布）
                PtiloImageLoadFrameSettingsCard(
                  store: widget.settingsStore,
                  showPreview: false,
                ),
                const SizedBox(height: 14),
                PtiloSettingsGroupCard(
                  title: ptiloL10n(context, '图片交互', 'Image Interaction'),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      PtiloSegmentedSwitchTile(
                        tileKey: const ValueKey(
                          'detail_live_image_wheel_horizontal',
                        ),
                        index: 0,
                        count: 2,
                        icon: Icons.swap_horiz_rounded,
                        title: ptiloL10n(
                          context,
                          '图片上滚轮横向滚动',
                          'Horizontal Wheel Scroll on Image',
                        ),
                        subtitle: ptiloL10n(
                          context,
                          '开启时，在多图画布上滚动滚轮横向翻页；在图片外仍滚动详情页',
                          'Scroll wheel over the image scrolls horizontally; outside scrolls the detail page',
                        ),
                        value: loadPtiloDetailImageWheelHorizontalScroll(
                          widget.settingsStore,
                        ),
                        onChanged: (v) => widget.settingsStore.setValue(
                          kPtiloDetailImageWheelHorizontalScrollKey,
                          v,
                        ),
                      ),
                      PtiloSegmentedSwitchTile(
                        tileKey: const ValueKey(
                          'detail_live_swipe_switch_artwork',
                        ),
                        index: 1,
                        count: 2,
                        icon: Icons.swipe_rounded,
                        title: ptiloL10n(
                          context,
                          '左右滑动切换作品',
                          'Swipe to Switch Artwork',
                        ),
                        subtitle: ptiloL10n(
                          context,
                          '开启后，在单图画布上左右滑动可切换上一/下一作品（默认关闭）',
                          'Swipe horizontally on a single-page image to switch artworks (off by default)',
                        ),
                        value: loadPtiloDetailSwipeSwitchArtwork(
                          widget.settingsStore,
                        ),
                        onChanged: (v) => widget.settingsStore.setValue(
                          kPtiloDetailSwipeSwitchArtworkKey,
                          v,
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 14),
                PtiloSettingsGroupCard(
                  title: ptiloL10n(context, '标签展示', 'Tag Display'),
                  child: PtiloSegmentedSwitchTile(
                    tileKey: const ValueKey(
                      'detail_live_tags_group_by_category',
                    ),
                    index: 0,
                    count: 1,
                    icon: Icons.category_outlined,
                    title: ptiloL10n(
                      context,
                      '标签默认按分类分组',
                      'Group Tags by Category',
                    ),
                    subtitle: ptiloL10n(
                      context,
                      '默认开启；关闭后标签卡恢复原始标签流，仍可在卡片内临时切换',
                      'On by default; turning it off restores the flat tag flow, and the card keeps its own toggle',
                    ),
                    value: loadPtiloDetailTagsGroupByCategory(
                      widget.settingsStore,
                    ),
                    onChanged: (v) => widget.settingsStore.setValue(
                      kPtiloDetailTagsGroupByCategoryKey,
                      v,
                    ),
                  ),
                ),
                const SizedBox(height: 14),
                PtiloUgoiraSettings(store: widget.settingsStore),
                const SizedBox(height: 14),

                // 3. 播放器内核：网络视频在 Rossi MPV / Fushi / WebView 应急回退之间切换
                PtiloSettingsGroupCard(
                  title: context.t.ptilo.video_player_backend,
                  subtitle: context.t.ptilo.video_player_backend_description,
                  child: PtiloConnectedPillGroup<MediaPlayerBackendKind>(
                    keyPrefix: 'detail_live_player_backend',
                    selectedValue: PtiloMediaPreferences(widget.settingsStore)
                        .backend,
                    onSelected: (kind) {
                      widget.settingsStore.setValue(
                        PtiloMediaPreferences.backendKey,
                        kind.name,
                      );
                      setState(() {});
                    },
                    options: [
                      (
                        value: MediaPlayerBackendKind.rossi,
                        label: 'Rossi MPV',
                        icon: Icons.movie_filter_rounded,
                      ),
                      (
                        value: MediaPlayerBackendKind.fushi,
                        label: context.t.ptilo.video_player_fushi,
                        icon: Icons.smart_display_rounded,
                      ),
                      (
                        value: MediaPlayerBackendKind.webview,
                        label: context.t.ptilo.video_player_webview,
                        icon: Icons.public_rounded,
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 14),

                // 3. 展开方式、固定与侧栏宽度（持久化）
                PtiloSettingsGroupCard(
                  title: ptiloL10n(
                    context,
                    '展开方式与固定（持久化）',
                    'Presentation & Pinning',
                  ),
                  subtitle: ptiloL10n(
                    context,
                    '侧栏 / 居中 / 圆顶与固定状态均按当前作用域持久保存；居中时悬停返回统一固定在左上角',
                    'Persisted per context or globally; centered mode keeps hover back at top-left',
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      PtiloConnectedPillGroup<_DetailLayoutChoice>(
                        keyPrefix: 'detail_live_layout_choice',
                        expand: false,
                        selectedValue: layoutChoice,
                        onSelected: (choice) {
                          final (style, side) = choice.pair;
                          _mutateConfig(
                            customization,
                            (c) => c.copyWith(
                              presentationStyle: style,
                              sidebarSide: side,
                            ),
                          );
                        },
                        options: [
                          for (final opt in _DetailLayoutChoice.values)
                            (value: opt, label: opt.label, icon: opt.icon),
                        ],
                      ),
                      const SizedBox(height: 10),
                      PtiloSegmentedSwitchTile(
                        tileKey: const ValueKey(
                          'detail_live_auto_narrow_width',
                        ),
                        index: 0,
                        count: 1,
                        icon: Icons.fit_screen_rounded,
                        title: ptiloL10n(
                          context,
                          '窄宽度自动切换布局',
                          'Adapt layout for narrow widths',
                        ),
                        subtitle: ptiloL10n(
                          context,
                          '侧栏空间不足时自动切换到备用详情模式，默认使用悬浮居中',
                          'Switch to a fallback detail mode when the sidebar leaves too little room; floating center is the default',
                        ),
                        value: cfg.autoAdaptForNarrowWidth,
                        onChanged: (v) => _mutateConfig(
                          customization,
                          (c) => c.copyWith(autoAdaptForNarrowWidth: v),
                        ),
                      ),
                      if (cfg.autoAdaptForNarrowWidth) ...[
                        const SizedBox(height: 10),
                        Padding(
                          padding: const EdgeInsets.symmetric(horizontal: 4),
                          child: Text(
                            ptiloL10n(
                              context,
                              '空间不足时使用',
                              'Fallback mode when space is tight',
                            ),
                            style: tt.labelLarge?.copyWith(
                              fontWeight: FontWeight.w700,
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ),
                        const SizedBox(height: 6),
                        PtiloConnectedPillGroup<PtiloDetailPresentationStyle>(
                          keyPrefix: 'detail_live_narrow_fallback',
                          expand: false,
                          selectedValue: cfg.narrowWidthFallbackStyle,
                          onSelected: (style) => _mutateConfig(
                            customization,
                            (c) => c.copyWith(narrowWidthFallbackStyle: style),
                          ),
                          options: [
                            (
                              value:
                                  PtiloDetailPresentationStyle.floatingCenter,
                              label: ptiloL10n(
                                context,
                                '悬浮居中',
                                'Floating center',
                              ),
                              icon: Icons.picture_in_picture_alt_rounded,
                            ),
                            (
                              value: PtiloDetailPresentationStyle.domeSheet,
                              label: ptiloL10n(context, '圆顶展开', 'Dome sheet'),
                              icon: Icons.vertical_align_top_rounded,
                            ),
                          ],
                        ),
                      ],
                      if (cfg.presentationStyle ==
                          PtiloDetailPresentationStyle.sidePanel) ...[
                        const SizedBox(height: 10),
                        PtiloSegmentedSwitchTile(
                          tileKey: const ValueKey('detail_live_pin_sidebar'),
                          index: 0,
                          count: 1,
                          icon: Icons.push_pin_rounded,
                          title: ptiloL10n(
                            context,
                            '固定侧栏 (Pin)',
                            'Pin Sidebar',
                          ),
                          subtitle: ptiloL10n(
                            context,
                            '开启时停靠在内容旁；关闭后以悬浮侧栏覆盖显示',
                            'Dock beside content when pinned; float over otherwise',
                          ),
                          value: cfg.sidebarPinned,
                          onChanged: (v) => _mutateConfig(
                            customization,
                            (c) => c.copyWith(sidebarPinned: v),
                          ),
                        ),
                        const SizedBox(height: 8),
                        PtiloLabeledSliderRow(
                          label: ptiloL10n(context, '侧栏宽度', 'Sidebar Width'),
                          valueText: '${cfg.sidebarWidth.round()}dp',
                          value: cfg.sidebarWidth.clamp(280.0, 640.0),
                          min: 280,
                          max: 640,
                          divisions: 18,
                          onChanged: (v) => _mutateConfig(
                            customization,
                            (c) => c.copyWith(sidebarWidth: v.roundToDouble()),
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
                const SizedBox(height: 14),

                // 3. 窗口与模式控制按钮自定义（排序 + 显示 / 更多 / 隐藏，保留第一行原版「作者·推荐 / 阅读 / 更多」）
                PtiloSettingsGroupCard(
                  title: ptiloL10n(
                    context,
                    '窗口与模式控制按钮',
                    'Window & Mode Controls',
                  ),
                  subtitle: ptiloL10n(
                    context,
                    '管理「固定 / 悬浮气泡 / 展开方式 / 弹幕 / 关闭」的顺序与显隐；原第一行「作者·推荐 / 阅读 / 更多」始终保留',
                    'Configure Pin, Bubble, Layout, Danmaku, and Close; the primary Author / Read / More row stays intact',
                  ),
                  child: Column(
                    children: [
                      PtiloActionRuleEditor(
                        specs: [
                          for (final r in rules)
                            PtiloHeaderActionSpec(
                              id: r.id,
                              key: ValueKey('detail_toolbar_rule_${r.id}'),
                              label: PtiloDetailToolbarActionIds.labelOf(r.id),
                              icon: VenireAutoGlyphIcon.fromIconData(
                                _iconForAction(r.id),
                                size: 17,
                              ),
                              defaultPlacement: PtiloDetailZoneConfig
                                  .defaultToolbarActions
                                  .firstWhere(
                                    (d) => d.id == r.id,
                                    orElse: () => r,
                                  )
                                  .placement,
                            ),
                        ],
                        rules: rules,
                        mode: VenireActionRuleEditorMode.fromWire(
                          widget.settingsStore.stringValue(
                            kPtiloTopBarEditorModeKey,
                            VenireTopWorkspaceRuleKernel
                                .preferredMode
                                .value
                                .name,
                          ),
                          fallback:
                              VenireTopWorkspaceRuleKernel.preferredMode.value,
                        ),
                        onModeChanged: (next) {
                          VenireTopWorkspaceRuleKernel.preferredMode.value =
                              next;
                          widget.settingsStore.setValue(
                            kPtiloTopBarEditorModeKey,
                            next.name,
                          );
                        },
                        onRulesChanged: (next) =>
                            _setToolbarRules(customization, next),
                      ),
                      const SizedBox(height: 8),
                      PtiloSegmentedSwitchTile(
                        tileKey: const ValueKey('detail_live_compact_buttons'),
                        index: 0,
                        count: 2,
                        icon: Icons.compress_rounded,
                        title: ptiloL10n(
                          context,
                          '工具区紧凑图标模式',
                          'Compact Icon-Only Toolbar',
                        ),
                        subtitle: ptiloL10n(
                          context,
                          '省略文字标签，单行可容纳更多快捷按钮',
                          'Hide text labels to fit more actions in a single row',
                        ),
                        value: cfg.compactButtons,
                        onChanged: (v) => _mutateConfig(
                          customization,
                          (c) => c.copyWith(compactButtons: v),
                        ),
                      ),
                      PtiloSegmentedSwitchTile(
                        tileKey: const ValueKey('detail_live_show_drag_handle'),
                        index: 1,
                        count: 2,
                        icon: Icons.drag_handle_rounded,
                        title: ptiloL10n(
                          context,
                          '显示工具区顶部拖动手柄',
                          'Show Toolbar Drag Handle',
                        ),
                        value: cfg.showDragHandle,
                        onChanged: (v) => _mutateConfig(
                          customization,
                          (c) => c.copyWith(showDragHandle: v),
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 14),

                // 4. 详情页多标签：位置、外观与宽度（按当前作用域持久化）
                PtiloSettingsGroupCard(
                  title: context.detailStrings.workTabs,
                  subtitle: ptiloL10n(
                    context,
                    '位置、封面与标题组合、标签最大宽度都按当前作用域保存',
                    'Placement, cover/label style and max width persist per scope',
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Wrap(
                        spacing: 4,
                        runSpacing: 4,
                        children: [
                          for (final mode in PtiloDetailTabsMode.values)
                            VenireAnimatedPill(
                              key: ValueKey('detail_tabs_mode_${mode.name}'),
                              selected: cfg.tabsMode == mode,
                              label: switch (mode) {
                                PtiloDetailTabsMode.inline =>
                                  context.detailStrings.tabsInline,
                                PtiloDetailTabsMode.hover =>
                                  context.detailStrings.tabsHover,
                                PtiloDetailTabsMode.belowImage =>
                                  context.detailStrings.tabsBelow,
                                PtiloDetailTabsMode.module =>
                                  context.detailStrings.tabsModule,
                              },
                              onTap: () => _mutateConfig(
                                customization,
                                (c) => c.copyWith(tabsMode: mode),
                              ),
                            ),
                        ],
                      ),
                      const SizedBox(height: 10),
                      Text(
                        ptiloL10n(context, '标签外观', 'Tab Style'),
                        style: tt.labelLarge?.copyWith(
                          fontWeight: FontWeight.w700,
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                      const SizedBox(height: 6),
                      PtiloConnectedPillGroup<PtiloDetailTabsStyle>(
                        keyPrefix: 'detail_tabs_style',
                        expand: false,
                        selectedValue: cfg.tabsStyle,
                        onSelected: (style) => _mutateConfig(
                          customization,
                          (c) => c.copyWith(tabsStyle: style),
                        ),
                        options: [
                          (
                            value: PtiloDetailTabsStyle.standard,
                            label: ptiloL10n(context, '封面+标题', 'Cover + title'),
                            icon: Icons.photo_library_rounded,
                          ),
                          (
                            value: PtiloDetailTabsStyle.compact,
                            label: ptiloL10n(context, '紧凑', 'Compact'),
                            icon: Icons.compress_rounded,
                          ),
                          (
                            value: PtiloDetailTabsStyle.coverOnly,
                            label: ptiloL10n(context, '仅封面', 'Cover only'),
                            icon: Icons.image_rounded,
                          ),
                          (
                            value: PtiloDetailTabsStyle.labelOnly,
                            label: ptiloL10n(context, '仅标题', 'Title only'),
                            icon: Icons.text_fields_rounded,
                          ),
                        ],
                      ),
                      const SizedBox(height: 10),
                      PtiloLabeledSliderRow(
                        label: ptiloL10n(context, '标签最大宽度', 'Max Tab Width'),
                        valueText: '${cfg.effectiveTabsMaxWidth.round()}dp',
                        value: cfg.effectiveTabsMaxWidth,
                        min: PtiloDetailZoneConfig.minTabsMaxWidth,
                        max: PtiloDetailZoneConfig.maxTabsMaxWidth,
                        divisions: 8,
                        sliderKey: const ValueKey('detail_tabs_max_width'),
                        onChanged: (v) => _mutateConfig(
                          customization,
                          (c) => c.copyWith(tabsMaxWidth: v),
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 14),
                PtiloSettingsGroupCard(
                  title: ptiloL10n(context, '详情页模块顺序', 'Detail Module Order'),
                  subtitle: ptiloL10n(
                    context,
                    '拖拽或点击上下箭头调整「标题作者 / 标签 / 评论 / 画师作品 / 相关推荐 / 统计与原网址」的排列顺序',
                    'Drag or use arrows to reorder artwork detail sections',
                  ),
                  child: PtiloDetailModuleOrderEditor(
                    order: cfg.normalizedModuleOrder(),
                    onChanged: (nextOrder) => _mutateConfig(
                      customization,
                      (c) => c.reorderModules(nextOrder),
                    ),
                  ),
                ),
                const SizedBox(height: 14),

                // 4. 画布弹幕快捷控制
                PtiloSettingsGroupCard(
                  title: ptiloL10n(context, '画布弹幕控制', 'Canvas Danmaku'),
                  subtitle: ptiloL10n(
                    context,
                    '点「关」立即移除画面上的弹幕浮层',
                    'Tap Off to hide danmaku on the artwork immediately',
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      PtiloConnectedPillGroup<bool>(
                        keyPrefix: 'detail_live_danmaku_toggle',
                        selectedValue: danmakuActive,
                        onSelected: (enabled) =>
                            widget.settingsStore.setValues({
                              'danmaku.enabled': enabled,
                              if (enabled) 'danmaku.showInDetail': true,
                            }),
                        options: [
                          (
                            value: false,
                            label: ptiloL10n(context, '关', 'Off'),
                            icon: Icons.subtitles_off_rounded,
                          ),
                          (
                            value: true,
                            label: ptiloL10n(context, '开', 'On'),
                            icon: Icons.subtitles_rounded,
                          ),
                        ],
                      ),
                      if (danmakuActive) ...[
                        const SizedBox(height: 10),
                        PtiloConnectedPillGroup<String>(
                          keyPrefix: 'detail_live_danmaku_area',
                          expand: false,
                          selectedValue: danmaku.displayArea,
                          onSelected: (v) => widget.settingsStore.setValue(
                            'danmaku.displayArea',
                            v,
                          ),
                          options: [
                            (
                              value: 'TOP_QUARTER',
                              label: ptiloL10n(context, '顶部 25%', 'Top 25%'),
                              icon: Icons.vertical_align_top_rounded,
                            ),
                            (
                              value: 'TOP_HALF',
                              label: ptiloL10n(context, '上半屏', 'Top Half'),
                              icon: Icons.splitscreen_rounded,
                            ),
                            (
                              value: 'EDGE_BANDS',
                              label: ptiloL10n(context, '避让中心', 'Edge Bands'),
                              icon: Icons.crop_free_rounded,
                            ),
                            (
                              value: 'FULL',
                              label: ptiloL10n(context, '全画幅', 'Full'),
                              icon: Icons.fullscreen_rounded,
                            ),
                          ],
                        ),
                        const SizedBox(height: 8),
                        PtiloLabeledSliderRow(
                          label: ptiloL10n(context, '弹幕透明度', 'Opacity'),
                          valueText: '${(danmaku.globalAlpha * 100).round()}%',
                          value: danmaku.globalAlpha,
                          min: 0.25,
                          max: 1.0,
                          divisions: 15,
                          onChanged: (v) => widget.settingsStore.setValue(
                            'danmaku.globalAlpha',
                            v,
                          ),
                        ),
                        Wrap(
                          spacing: 6,
                          runSpacing: 6,
                          children: [
                            for (final src in DanmakuSource.values)
                              VenireAnimatedPill(
                                label: src.label,
                                selected: widget.controller.danmakuSources
                                    .contains(src),
                                onTap: () {
                                  final v = !widget.controller.danmakuSources
                                      .contains(src);
                                  widget.controller.toggleDanmakuSource(src, v);
                                  widget.settingsStore.setValue(
                                    'danmaku.source.${src.name}',
                                    v,
                                  );
                                },
                              ),
                          ],
                        ),
                      ],
                    ],
                  ),
                ),
              ],
            ),
          );
        },
      ),
    );
  }
}
