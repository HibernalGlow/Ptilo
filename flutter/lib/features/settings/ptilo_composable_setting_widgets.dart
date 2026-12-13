import 'dart:async';

import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

/// 汇总所有可钉到看板与参与「最近更新 / 最常使用」排序的 Ptilo 设置条目（ADR-0029）。
List<VenireSettingEntry> ptiloComposableSettingEntries(
  BuildContext context, {
  required PtiloSettingsStore store,
  required PtiloWorkspaceController controller,
  VoidCallback? onOpenSettings,
}) {
  void setBool(String key, bool v) => unawaited(store.setValue(key, v));
  final appearanceLabel = ptiloL10n(context, '外观与主题', 'Appearance');
  final networkLabel = ptiloL10n(context, '网络与图床', 'Network');
  final browseLabel = ptiloL10n(context, '浏览与交互', 'Browse');

  final blackTheme = store.boolValue('appearance.blackTheme', false);
  final directConnect = store.boolValue('network.directConnect', true);
  final secureDns = store.boolValue('network.useSecureDns', true);
  final masonryHorizontal = store.boolValue('cards.masonryHorizontalMode', false);
  final danmakuEnabled = store.boolValue('danmaku.enabled', true);

  return [
    ...ptiloCardsSettingEntries(
      context,
      store: store,
      controller: controller,
      onOpenCardsSettings: onOpenSettings,
    ),
    VenireSettingEntry(
      id: 'cards.masonry_horizontal',
      keys: const ['cards.masonryHorizontalMode'],
      label: ptiloL10n(context, '瀑布流横向翻页模式', 'Masonry Horizontal Paging'),
      sectionLabel: browseLabel,
      icon: Icons.view_week_rounded,
      visible: masonryHorizontal,
      onVisibleChanged: (v) => setBool('cards.masonryHorizontalMode', v),
      onOpenInSettings: onOpenSettings,
      editorBuilder: (_) => const SizedBox.shrink(),
    ),
    VenireSettingEntry(
      id: 'appearance.black_theme',
      keys: const ['appearance.blackTheme'],
      label: ptiloL10n(context, '纯黑深色模式', 'Pure Black Dark Theme'),
      sectionLabel: appearanceLabel,
      icon: Icons.dark_mode_outlined,
      visible: blackTheme,
      onVisibleChanged: (v) => setBool('appearance.blackTheme', v),
      onOpenInSettings: onOpenSettings,
      editorBuilder: (_) => const SizedBox.shrink(),
    ),
    VenireSettingEntry(
      id: 'network.direct_connect',
      keys: const ['network.directConnect'],
      label: ptiloL10n(context, '直连加速', 'Direct Connect'),
      sectionLabel: networkLabel,
      icon: Icons.bolt_rounded,
      visible: directConnect,
      onVisibleChanged: (v) => setBool('network.directConnect', v),
      onOpenInSettings: onOpenSettings,
      editorBuilder: (_) => const SizedBox.shrink(),
    ),
    VenireSettingEntry(
      id: 'network.secure_dns',
      keys: const ['network.useSecureDns'],
      label: ptiloL10n(context, '加密 DNS (DoH)', 'Secure DNS (DoH)'),
      sectionLabel: networkLabel,
      icon: Icons.dns_outlined,
      visible: secureDns,
      onVisibleChanged: (v) => setBool('network.useSecureDns', v),
      onOpenInSettings: onOpenSettings,
      editorBuilder: (_) => const SizedBox.shrink(),
    ),
    VenireSettingEntry(
      id: 'danmaku.enabled',
      keys: const ['danmaku.enabled'],
      label: ptiloL10n(context, '详情页弹幕', 'Detail Danmaku'),
      sectionLabel: browseLabel,
      icon: Icons.subtitles_outlined,
      visible: danmakuEnabled,
      onVisibleChanged: (v) => setBool('danmaku.enabled', v),
      onOpenInSettings: onOpenSettings,
      editorBuilder: (_) => const SizedBox.shrink(),
    ),
  ];
}

/// 解析设置小组件及动态活动小组件的人类可读标题；非设置类 ID 返回 null。
String? resolvePtiloSettingWidgetTitle(
  BuildContext context,
  String widgetId,
  List<VenireSettingEntry> entries,
) {
  if (widgetId == VenireSettingEntry.recentSettingsWidgetId) {
    return ptiloL10n(context, '最近更新设置', 'Recently Updated Settings');
  }
  if (widgetId == VenireSettingEntry.frequentSettingsWidgetId) {
    return ptiloL10n(context, '最常使用设置', 'Most Used Settings');
  }
  final entryId = VenireSettingEntry.entryIdFromWidgetId(widgetId);
  if (entryId == null) return null;
  for (final e in entries) {
    if (e.id == entryId) return e.label;
  }
  return entryId;
}

/// 渲染任意看板上的 `setting:<id>` / `settings:recent` / `settings:frequent` 槽位；
/// 若非设置类小组件则返回 null 交由宿主看板处理。
Widget? buildPtiloSettingBoardSlot(
  BuildContext context, {
  required VenireWidgetScope scope,
  required Widget editControls,
  required PtiloSettingsStore store,
  required PtiloWorkspaceController controller,
  required List<VenireSettingEntry> entries,
  VoidCallback? onOpenSettings,
}) {
  if (scope.id == VenireSettingEntry.recentSettingsWidgetId) {
    return PtiloSettingsActivityWidget(
      mode: 'recent',
      scope: scope,
      editControls: editControls,
      store: store,
      entries: entries,
      onOpenSettings: onOpenSettings,
    );
  }
  if (scope.id == VenireSettingEntry.frequentSettingsWidgetId) {
    return PtiloSettingsActivityWidget(
      mode: 'frequent',
      scope: scope,
      editControls: editControls,
      store: store,
      entries: entries,
      onOpenSettings: onOpenSettings,
    );
  }
  final entryId = VenireSettingEntry.entryIdFromWidgetId(scope.id);
  if (entryId == null) return null;
  VenireSettingEntry? matched;
  for (final e in entries) {
    if (e.id == entryId) {
      matched = e;
      break;
    }
  }
  if (matched == null) return const SizedBox.shrink();
  return VenireSettingWidget(
    entry: matched,
    scope: scope,
    editControls: editControls,
    onOpenEntry: onOpenSettings,
    strings: VenireSettingWidgetStrings(
      onLabel: ptiloL10n(context, '已开启', 'On'),
      offLabel: ptiloL10n(context, '已关闭', 'Off'),
      openInSettingsTooltip: ptiloL10n(context, '在设置中打开', 'Open in Settings'),
      nativeModeLabel: ptiloL10n(context, '原样', 'Native'),
      widgetModeLabel: ptiloL10n(context, '小组件', 'Widget'),
    ),
  );
}

/// 动态设置活动小组件：消费 Rust `settings.activity.top`（仅统计本机修改次数，ADR-0029）。
class PtiloSettingsActivityWidget extends StatefulWidget {
  const PtiloSettingsActivityWidget({
    super.key,
    required this.mode,
    required this.scope,
    required this.editControls,
    required this.store,
    required this.entries,
    this.onOpenSettings,
  });

  final String mode; // 'recent' | 'frequent'
  final VenireWidgetScope scope;
  final Widget editControls;
  final PtiloSettingsStore store;
  final List<VenireSettingEntry> entries;
  final VoidCallback? onOpenSettings;

  @override
  State<PtiloSettingsActivityWidget> createState() =>
      _PtiloSettingsActivityWidgetState();
}

class _PtiloSettingsActivityWidgetState
    extends State<PtiloSettingsActivityWidget> {
  List<({String id, int editCount, int lastEditedAt, double score})> _ranked =
      const [];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    widget.store.addListener(_refresh);
    unawaited(_refresh());
  }

  @override
  void didUpdateWidget(covariant PtiloSettingsActivityWidget oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!identical(oldWidget.store, widget.store)) {
      oldWidget.store.removeListener(_refresh);
      widget.store.addListener(_refresh);
      unawaited(_refresh());
    } else if (oldWidget.mode != widget.mode) {
      unawaited(_refresh());
    }
  }

  @override
  void dispose() {
    widget.store.removeListener(_refresh);
    super.dispose();
  }

  Future<void> _refresh() async {
    try {
      final rows = await widget.store.client.fetchTopSettingsActivity(
        mode: widget.mode,
        limit: 5,
        entries: [
          for (final e in widget.entries) (id: e.id, keys: e.keys),
        ],
      );
      if (!mounted) return;
      setState(() {
        _ranked = rows;
        _loading = false;
      });
    } catch (_) {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final isFrequent = widget.mode == 'frequent';
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final byId = {for (final e in widget.entries) e.id: e};

    return VenireWidgetCardShell(
      title: isFrequent
          ? ptiloL10n(context, '最常使用设置', 'Most Used Settings')
          : ptiloL10n(context, '最近更新设置', 'Recently Updated'),
      subtitle: isFrequent
          ? ptiloL10n(context, '按本机修改频次排序', 'Ranked by local edits')
          : ptiloL10n(context, '本机最近调整的设置', 'Recently edited locally'),
      icon: isFrequent ? Icons.local_fire_department_rounded : Icons.history_rounded,
      accentRole: isFrequent
          ? WidgetAccentRole.tertiary
          : WidgetAccentRole.secondary,
      surfaceStyle: widget.scope.surfaceStyle,
      chromeMode: widget.scope.chromeMode,
      shapeToken: widget.scope.shapeToken,
      seedKey: widget.scope.id,
      isEditing: widget.scope.isEditing,
      editControls: widget.editControls,
      onOpenFullView: widget.onOpenSettings,
      useCardLayoutScope: true,
      child: _loading
          ? const Center(
              child: SizedBox.square(
                dimension: 24,
                child: M3ELoadingIndicator(size: 24),
              ),
            )
          : _ranked.isEmpty
          ? Center(
              child: Text(
                ptiloL10n(
                  context,
                  '调整任意设置后将自动出现在这里',
                  'Edited settings will appear here automatically',
                ),
                textAlign: TextAlign.center,
                style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
            )
          : ListView.separated(
              padding: EdgeInsets.zero,
              itemCount: _ranked.length,
              separatorBuilder: (_, _) => const SizedBox(height: 4),
              itemBuilder: (context, index) {
                final item = _ranked[index];
                final entry = byId[item.id];
                if (entry == null) return const SizedBox.shrink();
                final hasSwitch =
                    entry.visible != null && entry.onVisibleChanged != null;
                return Row(
                  children: [
                    VenireAutoGlyphIcon.fromIconData(
                      entry.icon,
                      size: 16,
                      color: scheme.primary,
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Text(
                        entry.label,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: tt.labelLarge?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                    if (isFrequent)
                      Padding(
                        padding: const EdgeInsets.only(right: 6),
                        child: Text(
                          '${item.editCount}×',
                          style: tt.labelSmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ),
                    if (hasSwitch)
                      VenireSwitch(
                        value: entry.visible!,
                        onChanged: widget.scope.isEditing
                            ? null
                            : entry.onVisibleChanged,
                      ),
                  ],
                );
              },
            ),
    );
  }
}

/// 可选目标看板列表（默认首推 Ptilo「我的」看板，另支持各子页面顶部）。
List<({String boardId, String label})> ptiloPinTargetBoards(
  BuildContext context,
) => [
  (boardId: 'me', label: ptiloL10n(context, '我的工作台（默认）', 'Me Board (Default)')),
  (boardId: 'pageTop.discover', label: ptiloL10n(context, '发现页顶部', 'Discover Top')),
  (boardId: 'pageTop.following', label: ptiloL10n(context, '动态页顶部', 'Following Top')),
  (boardId: 'pageTop.library', label: ptiloL10n(context, '收藏库顶部', 'Library Top')),
  (boardId: 'pageTop.search', label: ptiloL10n(context, '搜索页顶部', 'Search Top')),
];

/// 入口 1：从设置卡 / 实时预览卡片弹出「固定到…」，选择目标看板与展示形态。
Future<void> showPtiloPinSettingDialog(
  BuildContext context, {
  required PtiloSettingsStore store,
  required VenireSettingEntry entry,
}) async {
  var targetBoard = 'me';
  var presentation = WidgetPresentation.widget;
  final boards = ptiloPinTargetBoards(context);

  final confirmed = await showVenireOverlay<bool>(
    context: context,
    builder: (ctx) => StatefulBuilder(
      builder: (ctx, setState) {
        final tt = Theme.of(ctx).textTheme;
        return VenireDialogShell(
          title: ptiloL10n(ctx, '固定「${entry.label}」到…', 'Pin "${entry.label}" to…'),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 400),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  ptiloL10n(ctx, '目标看板', 'Target Board'),
                  style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w700),
                ),
                const SizedBox(height: 8),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    for (final b in boards)
                      ChoiceChip(
                        label: Text(b.label),
                        selected: targetBoard == b.boardId,
                        onSelected: (_) => setState(() => targetBoard = b.boardId),
                      ),
                  ],
                ),
                const SizedBox(height: 14),
                Text(
                  ptiloL10n(ctx, '展示形态', 'Presentation'),
                  style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w700),
                ),
                const SizedBox(height: 8),
                ConnectedButtonGroup.singleSelect<WidgetPresentation>(
                  size: ConnectedButtonSize.xs,
                  equalWidth: true,
                  selected: presentation,
                  onChanged: (m) => setState(() => presentation = m),
                  options: [
                    ConnectedButtonOption(
                      value: WidgetPresentation.widget,
                      icon: const GlyphIcon(AppGlyphs.dashboard, size: 14),
                      label: Text(ptiloL10n(ctx, '小组件化', 'Widgetized')),
                    ),
                    ConnectedButtonOption(
                      value: WidgetPresentation.native,
                      icon: const GlyphIcon(AppGlyphs.sliders, size: 14),
                      label: Text(ptiloL10n(ctx, '原样嵌入', 'Native')),
                    ),
                  ],
                ),
              ],
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(ctx).pop(false),
              child: Text(ptiloL10n(ctx, '取消', 'Cancel')),
            ),
            FilledButton(
              onPressed: () => Navigator.of(ctx).pop(true),
              child: Text(ptiloL10n(ctx, '固定', 'Pin')),
            ),
          ],
        );
      },
    ),
  );
  if (confirmed != true) return;
  await store.pinWidgetToBoard(
    targetBoard,
    PtiloMeWidgetPlacement(
      id: entry.widgetId,
      span: entry.defaultSpan,
      presentation: presentation,
    ),
  );
  if (context.mounted) {
    final targetLabel = boards
        .firstWhere((b) => b.boardId == targetBoard, orElse: () => boards.first)
        .label;
    CalmToast.show(
      context,
      title: ptiloL10n(
        context,
        '已固定「${entry.label}」到$targetLabel',
        'Pinned "${entry.label}" to $targetLabel',
      ),
      tone: CalmTone.success,
    );
  }
}

/// 入口 2：看板编辑态下的「添加设置小组件」搜索选择器（支持单项设置 + 最近更新 / 最常使用）。
Future<void> showPtiloAddSettingWidgetDialog(
  BuildContext context, {
  required PtiloSettingsStore store,
  required PtiloWorkspaceController controller,
  required String boardId,
}) async {
  final entries = ptiloComposableSettingEntries(
    context,
    store: store,
    controller: controller,
  );
  var query = '';
  var presentation = WidgetPresentation.widget;

  await showVenireOverlay<void>(
    context: context,
    builder: (ctx) => StatefulBuilder(
      builder: (ctx, setState) {
        final q = query.trim().toLowerCase();
        final filtered = q.isEmpty
            ? entries
            : entries
                  .where(
                    (e) =>
                        e.label.toLowerCase().contains(q) ||
                        (e.sectionLabel?.toLowerCase().contains(q) ?? false) ||
                        e.id.toLowerCase().contains(q),
                  )
                  .toList(growable: false);
        final existingIds = {
          for (final p in store.boardPlacements(boardId))
            if (p.visible) p.id,
        };

        Future<void> addWidget(String widgetId, WidgetSpan span) async {
          await store.pinWidgetToBoard(
            boardId,
            PtiloMeWidgetPlacement(
              id: widgetId,
              span: span,
              presentation: presentation,
            ),
          );
          if (ctx.mounted) Navigator.of(ctx).pop();
        }

        return VenireDialogShell(
          title: ptiloL10n(ctx, '添加设置小组件', 'Add Setting Widget'),
          child: SizedBox(
            width: 420,
            height: 440,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                TextField(
                  decoration: InputDecoration(
                    isDense: true,
                    prefixIcon: const GlyphIcon(AppGlyphs.search, size: 18),
                    hintText: ptiloL10n(ctx, '搜索设置项…', 'Search settings…'),
                  ),
                  onChanged: (v) => setState(() => query = v),
                ),
                const SizedBox(height: 10),
                ConnectedButtonGroup.singleSelect<WidgetPresentation>(
                  size: ConnectedButtonSize.xs,
                  equalWidth: true,
                  selected: presentation,
                  onChanged: (m) => setState(() => presentation = m),
                  options: [
                    ConnectedButtonOption(
                      value: WidgetPresentation.widget,
                      icon: const GlyphIcon(AppGlyphs.dashboard, size: 14),
                      label: Text(ptiloL10n(ctx, '小组件化', 'Widgetized')),
                    ),
                    ConnectedButtonOption(
                      value: WidgetPresentation.native,
                      icon: const GlyphIcon(AppGlyphs.sliders, size: 14),
                      label: Text(ptiloL10n(ctx, '原样嵌入', 'Native')),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Expanded(
                  child: ListView(
                    children: [
                      if (q.isEmpty) ...[
                        ListTile(
                          dense: true,
                          leading: const GlyphIcon(AppGlyphs.history, size: 20),
                          title: Text(
                            ptiloL10n(ctx, '最近更新设置', 'Recently Updated Settings'),
                          ),
                          subtitle: Text(
                            ptiloL10n(ctx, '动态展示本机最近修改的设置', 'Dynamic local recent edits'),
                          ),
                          trailing: existingIds.contains(
                                VenireSettingEntry.recentSettingsWidgetId,
                              )
                              ? Text(ptiloL10n(ctx, '已添加', 'Pinned'))
                              : null,
                          onTap: () => addWidget(
                            VenireSettingEntry.recentSettingsWidgetId,
                            const WidgetSpan(cols: 2, rows: 2),
                          ),
                        ),
                        ListTile(
                          dense: true,
                          leading: const VenireAutoGlyphIcon.fromIconData(
                            Icons.local_fire_department_rounded,
                            size: 20,
                          ),
                          title: Text(
                            ptiloL10n(ctx, '最常使用设置', 'Most Used Settings'),
                          ),
                          subtitle: Text(
                            ptiloL10n(ctx, '按本机修改频次与时间衰减排序', 'Ranked by local edit frequency'),
                          ),
                          trailing: existingIds.contains(
                                VenireSettingEntry.frequentSettingsWidgetId,
                              )
                              ? Text(ptiloL10n(ctx, '已添加', 'Pinned'))
                              : null,
                          onTap: () => addWidget(
                            VenireSettingEntry.frequentSettingsWidgetId,
                            const WidgetSpan(cols: 2, rows: 2),
                          ),
                        ),
                        const VenireDivider(height: 12),
                      ],
                      for (final e in filtered)
                        ListTile(
                          dense: true,
                          leading: VenireAutoGlyphIcon.fromIconData(
                            e.icon,
                            size: 18,
                          ),
                          title: Text(e.label),
                          subtitle: e.sectionLabel != null
                              ? Text(e.sectionLabel!)
                              : null,
                          trailing: existingIds.contains(e.widgetId)
                              ? Text(ptiloL10n(ctx, '已添加', 'Pinned'))
                              : null,
                          onTap: () => addWidget(e.widgetId, e.defaultSpan),
                        ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(ctx).pop(),
              child: Text(ptiloL10n(ctx, '关闭', 'Close')),
            ),
          ],
        );
      },
    ),
  );
}

/// 子页面顶部可组合小组件看板（`pageTop.<pageId>`）：
/// 未固定任何小组件时完全不占高度（[SizedBox.shrink]）。
class PtiloPageTopWidgetBoard extends StatefulWidget {
  const PtiloPageTopWidgetBoard({
    super.key,
    required this.pageId,
    required this.store,
    required this.controller,
    this.onOpenSettings,
  });

  final String pageId;
  final PtiloSettingsStore store;
  final PtiloWorkspaceController controller;
  final VoidCallback? onOpenSettings;

  @override
  State<PtiloPageTopWidgetBoard> createState() =>
      _PtiloPageTopWidgetBoardState();
}

class _PtiloPageTopWidgetBoardState extends State<PtiloPageTopWidgetBoard> {
  bool _isEditing = false;

  String get _boardId => 'pageTop.${widget.pageId}';

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: Listenable.merge([widget.store, widget.controller]),
      builder: (context, _) {
        final placements = widget.store.boardPlacements(_boardId);
        if (placements.isEmpty) return const SizedBox.shrink();
        final width = MediaQuery.sizeOf(context).width;
        final columns = width < 600 ? 2 : 4;
        final entries = ptiloComposableSettingEntries(
          context,
          store: widget.store,
          controller: widget.controller,
          onOpenSettings: widget.onOpenSettings,
        );

        return Padding(
          padding: const EdgeInsets.only(bottom: 12),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Text(
                    ptiloL10n(context, '已固定设置', 'Pinned Settings'),
                    style: Theme.of(context).textTheme.labelLarge?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const Spacer(),
                  if (_isEditing)
                    TextButton.icon(
                      onPressed: () => showPtiloAddSettingWidgetDialog(
                        context,
                        store: widget.store,
                        controller: widget.controller,
                        boardId: _boardId,
                      ),
                      icon: const GlyphIcon(AppGlyphs.add, size: 15),
                      label: Text(ptiloL10n(context, '添加', 'Add')),
                    ),
                  TextButton(
                    onPressed: () => setState(() => _isEditing = !_isEditing),
                    child: Text(
                      _isEditing
                          ? ptiloL10n(context, '完成', 'Done')
                          : ptiloL10n(context, '编辑', 'Edit'),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 6),
              VenireWidgetBoard(
                slotKeyPrefix: 'page_top_${widget.pageId}_',
                placements: placements,
                isEditing: _isEditing,
                removeDeletesPlacement: true,
                columns: columns,
                cellHeight: 132,
                spacing: 10,
                titleResolver: (id) =>
                    resolvePtiloSettingWidgetTitle(context, id, entries) ?? id,
                onUpdatePlacements: (next) =>
                    widget.store.updateBoardPlacements(_boardId, next),
                onToggleEditing: () => setState(() => _isEditing = !_isEditing),
                itemBuilder: (ctx, scope, editControls) =>
                    buildPtiloSettingBoardSlot(
                      ctx,
                      scope: scope,
                      editControls: editControls,
                      store: widget.store,
                      controller: widget.controller,
                      entries: entries,
                      onOpenSettings: widget.onOpenSettings,
                    ) ??
                    const SizedBox.shrink(),
              ),
            ],
          ),
        );
      },
    );
  }
}
