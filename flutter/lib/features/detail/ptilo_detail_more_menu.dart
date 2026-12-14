import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 作品详情页「⋮ 更多」三段式菜单的持久化 scope 与设置键。
const String kPtiloDetailMoreMenuScope = 'ptilo_detail_more';
const String kPtiloDetailMoreMenuLayoutKey =
    'contextMenu.layout.$kPtiloDetailMoreMenuScope';

/// 「自定义此菜单…」入口文案：菜单行与编辑面板共用一份。
const String kPtiloDetailMoreMenuCustomizeLabel = '自定义此菜单…';

/// 从 [PtiloSettingsStore] 读取详情页「更多」菜单的用户自定义布局。
VenireContextMenuLayout? loadPtiloDetailMoreMenuLayout(
  PtiloSettingsStore? store,
) {
  if (store == null) return null;
  final raw = store.stringValue(kPtiloDetailMoreMenuLayoutKey, '').trim();
  if (raw.isEmpty) return null;
  try {
    final decoded = jsonDecode(raw);
    final layout = VenireContextMenuLayout.fromJson(decoded);
    return layout.isPristine ? null : layout;
  } catch (_) {
    return null;
  }
}

/// 持久化详情页「更多」菜单的三段式布局（顶部固定 / 常规 / 底部固定 / 排序 / 图标条）。
Future<void> savePtiloDetailMoreMenuLayout(
  PtiloSettingsStore store,
  VenireContextMenuLayout layout,
) {
  return store.setValue(
    kPtiloDetailMoreMenuLayoutKey,
    layout.isPristine ? '' : jsonEncode(layout.toJson()),
  );
}

/// 传给 [VenireContextMenuButton] 的完整详情页「更多」菜单规格。
@immutable
class PtiloDetailMoreMenuSpec {
  const PtiloDetailMoreMenuSpec({
    required this.definition,
    required this.viewOf,
    this.layout,
    this.onCustomize,
    this.customizeLabel = kPtiloDetailMoreMenuCustomizeLabel,
  });

  final VenireContextMenuDefinition definition;
  final VenireContextMenuViewOf viewOf;
  final VenireContextMenuLayout? layout;
  final VoidCallback? onCustomize;
  final String customizeLabel;
}

/// 构建与 CMP 原版一致的三段式详情页「⋮ 更多」菜单（顶部固定 + 常规列表 + 底部固定），
/// 底层复用 `venire_design_system` 的 [VenireContextMenuDefinition] 与 [VenireContextMenuLayout]。
PtiloDetailMoreMenuSpec buildPtiloDetailMoreMenuSpec({
  required BuildContext context,
  required PtiloDetailZoneConfig toolbarConfig,
  required String detailContextId,
  required PtiloDetailPresentationStyle presentationStyle,
  required PtiloDetailSidebarSide sidebarSide,
  required bool sidebarPinned,
  required bool danmakuEnabled,
  required bool isNovel,
  required bool hasRelatedWorks,
  PtiloSettingsStore? settingsStore,
  VoidCallback? onTogglePinned,
  VoidCallback? onPinToBubble,
  void Function(PtiloDetailPresentationStyle, PtiloDetailSidebarSide)?
  onChangeStyle,
  VoidCallback? onToggleDanmaku,
  VoidCallback? onOpenCustomizeToolbar,
  VoidCallback? onHandoffToRossi,
  VoidCallback? onHandoffRelated,
  VoidCallback? onOpenDanmakuControl,
  VoidCallback? onOpenAiCompare,
  VoidCallback? onOpenReverseSearch,
  VoidCallback? onOpenBookmarkOrganize,
  VoidCallback? onClose,
}) {
  final l10n = context.t.ptilo;
  final rulesById = {
    for (final r in toolbarConfig.normalizedToolbarRules()) r.id: r.placement,
  };
  bool isOverflow(String id) =>
      rulesById[id] == PtiloHeaderItemPlacement.overflow;

  final isSidePanel =
      presentationStyle == PtiloDetailPresentationStyle.sidePanel;

  final definition = VenireContextMenuDefinition(
    scope: kPtiloDetailMoreMenuScope,
    supportsIconStrip: true,
    entries: [
      // ── 顶部固定（含收进「更多」的窗口控制图标条 + CMP 原版置顶全屏阅读） ──
      VenireContextMenuEntry(
        id: 'detail_more.pin',
        group: 0,
        available:
            isSidePanel &&
            onTogglePinned != null &&
            isOverflow(PtiloDetailToolbarActionIds.pin),
        defaultPin: VenireContextMenuPin.top,
        defaultIconOnly: true,
      ),
      VenireContextMenuEntry(
        id: 'detail_more.bubble',
        group: 0,
        available:
            onPinToBubble != null &&
            isOverflow(PtiloDetailToolbarActionIds.bubble),
        defaultPin: VenireContextMenuPin.top,
        defaultIconOnly: true,
      ),
      VenireContextMenuEntry(
        id: 'detail_more.layout',
        group: 0,
        available:
            onChangeStyle != null &&
            isOverflow(PtiloDetailToolbarActionIds.layout),
        defaultPin: VenireContextMenuPin.top,
        defaultIconOnly: true,
      ),
      VenireContextMenuEntry(
        id: 'detail_more.handoff_rossi',
        group: 0,
        available: onHandoffToRossi != null && !isNovel,
        defaultPin: VenireContextMenuPin.top,
      ),

      // ── 中间常规操作 ──
      VenireContextMenuEntry(
        id: 'detail_more.handoff_related',
        group: 1,
        available: onHandoffRelated != null && hasRelatedWorks,
      ),
      VenireContextMenuEntry(
        id: 'detail_more.toggle_danmaku',
        group: 1,
        available:
            onToggleDanmaku != null &&
            isOverflow(PtiloDetailToolbarActionIds.danmaku),
      ),
      VenireContextMenuEntry(
        id: 'detail_more.danmaku_control',
        group: 2,
        available: onOpenDanmakuControl != null,
      ),
      VenireContextMenuEntry(
        id: 'detail_more.ai_compare',
        group: 2,
        available: onOpenAiCompare != null,
      ),
      VenireContextMenuEntry(
        id: 'detail_more.reverse_search',
        group: 2,
        available: onOpenReverseSearch != null,
      ),
      VenireContextMenuEntry(
        id: 'detail_more.organize_bookmark',
        group: 2,
        available: onOpenBookmarkOrganize != null,
      ),

      // ── 底部固定（工具区自定义 + CMP 原版置底关闭详情） ──
      VenireContextMenuEntry(
        id: 'detail_more.open_live_settings',
        group: 3,
        available: settingsStore != null && onOpenCustomizeToolbar != null,
        defaultPin: VenireContextMenuPin.bottom,
      ),
      VenireContextMenuEntry(
        id: 'detail_more.close_detail',
        group: 3,
        available: onClose != null,
        defaultPin: VenireContextMenuPin.bottom,
      ),
    ],
  );

  VenireContextMenuEntryView viewOf(VenireContextMenuEntry entry) =>
      switch (entry.id) {
        'detail_more.pin' => VenireContextMenuEntryView(
          key: const ValueKey('ptilo_detail_pin_toggle'),
          icon: sidebarPinned
              ? Icons.push_pin_rounded
              : Icons.push_pin_outlined,
          label: sidebarPinned ? '取消固定（切换为悬浮侧栏）' : '固定侧栏',
          checked: sidebarPinned,
          onPressed: onTogglePinned,
        ),
        'detail_more.bubble' => VenireContextMenuEntryView(
          key: const ValueKey('ptilo_detail_pop_out_bubble_btn'),
          icon: Icons.bubble_chart_outlined,
          label: '转为悬浮气泡',
          onPressed: onPinToBubble,
        ),
        'detail_more.layout' => VenireContextMenuEntryView(
          key: const ValueKey('detail_more_cycle_layout'),
          icon: PtiloDetailStyleSwitcher.activeIconFor(
            presentationStyle,
            sidebarSide,
          ),
          label: '切换展开方式',
          detail: PtiloDetailStyleSwitcher.activeLabelFor(
            presentationStyle,
            sidebarSide,
          ),
          onPressed: onChangeStyle == null
              ? null
              : () {
                  final next = switch (presentationStyle) {
                    PtiloDetailPresentationStyle.floatingCenter =>
                      PtiloDetailPresentationStyle.sidePanel,
                    PtiloDetailPresentationStyle.sidePanel =>
                      PtiloDetailPresentationStyle.domeSheet,
                    PtiloDetailPresentationStyle.domeSheet =>
                      PtiloDetailPresentationStyle.floatingCenter,
                  };
                  onChangeStyle(next, sidebarSide);
                },
        ),
        'detail_more.handoff_rossi' => VenireContextMenuEntryView(
          icon: Icons.menu_book_rounded,
          label: l10n
              .hand_off_to_the_rossi_reader_for_lossless_full_screen_viewing,
          onPressed: onHandoffToRossi,
        ),
        'detail_more.handoff_related' => VenireContextMenuEntryView(
          icon: Icons.collections_bookmark_outlined,
          label: l10n.reader_handoff_related,
          onPressed: onHandoffRelated,
        ),
        'detail_more.toggle_danmaku' => VenireContextMenuEntryView(
          key: const ValueKey('detail_more_toggle_danmaku'),
          icon: danmakuEnabled
              ? Icons.subtitles_rounded
              : Icons.subtitles_off_rounded,
          label: danmakuEnabled ? '关闭画布弹幕' : '开启画布弹幕',
          checked: danmakuEnabled,
          onPressed: onToggleDanmaku,
        ),
        'detail_more.danmaku_control' => VenireContextMenuEntryView(
          icon: Icons.subtitles_rounded,
          label: l10n.detail_danmaku,
          onPressed: onOpenDanmakuControl,
        ),
        'detail_more.ai_compare' => VenireContextMenuEntryView(
          icon: Icons.compare_rounded,
          label: l10n.detail_ai_compare,
          onPressed: onOpenAiCompare,
        ),
        'detail_more.reverse_search' => VenireContextMenuEntryView(
          icon: Icons.image_search_rounded,
          label: l10n.detail_reverse_search,
          onPressed: onOpenReverseSearch,
        ),
        'detail_more.organize_bookmark' => VenireContextMenuEntryView(
          key: const ValueKey('ptilo_detail_more_organize_bookmark'),
          icon: Icons.auto_fix_high_rounded,
          label: l10n.bookmark_org_menu_entry,
          onPressed: onOpenBookmarkOrganize,
        ),
        'detail_more.open_live_settings' => VenireContextMenuEntryView(
          key: const ValueKey('detail_more_open_live_settings'),
          // 与「自定义此菜单…」区分：这里是详情页 / 工具区布局。
          icon: Icons.dock_rounded,
          label: '自定义详情页与工具区',
          detail: PtiloDetailContextIds.labelOf(detailContextId),
          onPressed: onOpenCustomizeToolbar,
        ),
        'detail_more.close_detail' => VenireContextMenuEntryView(
          key: const ValueKey('ptilo_detail_top_close_btn'),
          icon: Icons.close_rounded,
          label: l10n.detail_close,
          onPressed: onClose,
        ),
        _ => VenireContextMenuEntryView(label: entry.id),
      };

  final layout = loadPtiloDetailMoreMenuLayout(settingsStore);

  return PtiloDetailMoreMenuSpec(
    definition: definition,
    viewOf: viewOf,
    layout: layout,
    onCustomize: settingsStore == null
        ? null
        : () => showVenireContextMenuCustomizeSheet(
            context: context,
            definition: definition,
            initialLayout: loadPtiloDetailMoreMenuLayout(settingsStore),
            viewOf: viewOf,
            title: '自定义详情页「更多」菜单',
            subtitle: '支持顶部固定 / 常规 / 底部固定三段布局、图标条与独立排序',
            customizeLabel: kPtiloDetailMoreMenuCustomizeLabel,
            onChanged: (next) =>
                savePtiloDetailMoreMenuLayout(settingsStore, next),
          ),
  );
}
