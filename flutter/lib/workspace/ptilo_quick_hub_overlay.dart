part of 'ptilo_interactive_workspace.dart';

/// 1:1 复刻原版 `PtiloGlobalHubOverlay.kt` 的 `DualColumnHubSheet`（「快捷中枢」：双列 / 扇形 / 分层 + 上下文菜单 + 工作区气泡）。
class _PtiloQuickHubOverlay extends StatelessWidget {
  const _PtiloQuickHubOverlay({
    required this.controller,
    required this.isPhone,
    required this.activeLayout,
    required this.onChangeLayout,
    required this.onSelectWorkspace,
    required this.onDismissWorkspace,
    required this.onOpenDiscoverFeed,
    required this.onDismiss,
  });

  final PtiloWorkspaceController controller;
  final bool isPhone;
  final int activeLayout;
  final ValueChanged<int> onChangeLayout;
  final ValueChanged<String> onSelectWorkspace;
  final ValueChanged<String> onDismissWorkspace;
  final VoidCallback onOpenDiscoverFeed;
  final VoidCallback onDismiss;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final workspaces = controller.bubbles.workspaces;
    final layoutLabels = const ['双列', '扇形', '分层'];

    return Positioned.fill(
      child: Stack(
        children: [
          Positioned.fill(
            child: GestureDetector(
              behavior: HitTestBehavior.translucent,
              onTap: onDismiss,
              child: const SizedBox.expand(),
            ),
          ),
          Align(
            alignment: isPhone
                ? Alignment.bottomCenter
                : Alignment.bottomCenter,
            child: SafeArea(
              child: Padding(
                padding: EdgeInsets.fromLTRB(
                  isPhone ? 12 : 96,
                  16,
                  16,
                  isPhone
                      ? (controller.bubbles.barState ==
                                BubbleBarVisualState.expanded
                            ? 156
                            : 84)
                      : 88,
                ),
                child: FadeScaleEnterBox(
                  child: ConstrainedBox(
                    constraints: const BoxConstraints(
                      minWidth: 310,
                      maxWidth: 440,
                    ),
                    child: Material(
                      key: const ValueKey('ptilo_quick_hub_sheet'),
                      color: scheme.surfaceContainerLow,
                      elevation: 8,
                      shadowColor: Colors.black.withValues(alpha: 0.22),
                      shape: RoundedSuperellipseBorder(
                        borderRadius: BorderRadius.circular(28),
                        side: BorderSide(
                          color: scheme.outlineVariant.withValues(alpha: 0.6),
                        ),
                      ),
                      clipBehavior: Clip.antiAlias,
                      child: Padding(
                        padding: const EdgeInsets.all(14),
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            Row(
                              children: [
                                Text(
                                  '快捷中枢',
                                  style: textTheme.titleSmall?.copyWith(
                                    fontWeight: FontWeight.w800,
                                    color: scheme.onSurface,
                                  ),
                                ),
                                const Spacer(),
                                Container(
                                  padding: const EdgeInsets.all(3),
                                  decoration: ShapeDecoration(
                                    color: scheme.surfaceContainerHigh,
                                    shape: VenireShapes.pillShape,
                                  ),
                                  child: Row(
                                    mainAxisSize: MainAxisSize.min,
                                    children: [
                                      for (
                                        var i = 0;
                                        i < layoutLabels.length;
                                        i++
                                      )
                                        GestureDetector(
                                          onTap: () => onChangeLayout(i),
                                          child: AnimatedContainer(
                                            duration: context
                                                .venireMotionDuration(
                                                  VenireMotion.fastEffects,
                                                ),
                                            curve: VenireMotion
                                                .standardSpatialCurve,
                                            padding: const EdgeInsets.symmetric(
                                              horizontal: 8,
                                              vertical: 3,
                                            ),
                                            decoration: ShapeDecoration(
                                              color: activeLayout == i
                                                  ? scheme.primaryContainer
                                                  : Colors.transparent,
                                              shape: VenireShapes.pillShape,
                                            ),
                                            child: Text(
                                              layoutLabels[i],
                                              style: textTheme.labelSmall
                                                  ?.copyWith(
                                                    fontWeight:
                                                        activeLayout == i
                                                        ? FontWeight.w700
                                                        : FontWeight.w500,
                                                    color: activeLayout == i
                                                        ? scheme
                                                              .onPrimaryContainer
                                                        : scheme
                                                              .onSurfaceVariant,
                                                  ),
                                            ),
                                          ),
                                        ),
                                    ],
                                  ),
                                ),
                                const SizedBox(width: 6),
                                Material(
                                  color: scheme.surfaceContainerHigh,
                                  shape: const CircleBorder(),
                                  clipBehavior: Clip.antiAlias,
                                  child: InkWell(
                                    onTap: onDismiss,
                                    child: const SizedBox(
                                      width: 28,
                                      height: 28,
                                      child: Icon(
                                        Icons.close_rounded,
                                        size: 14,
                                      ),
                                    ),
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 10),
                            Row(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      Text(
                                        '上下文菜单',
                                        style: textTheme.labelSmall?.copyWith(
                                          color: scheme.primary,
                                          fontWeight: FontWeight.w700,
                                        ),
                                      ),
                                      const SizedBox(height: 6),
                                      Text(
                                        '当前页面暂无额外操作',
                                        style: textTheme.bodySmall?.copyWith(
                                          color: scheme.onSurfaceVariant,
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                                const SizedBox(width: 10),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      Row(
                                        children: [
                                          Text(
                                            '工作区气泡 (${workspaces.length})',
                                            style: textTheme.labelSmall
                                                ?.copyWith(
                                                  color: scheme.tertiary,
                                                  fontWeight: FontWeight.w700,
                                                ),
                                          ),
                                          const Spacer(),
                                          Material(
                                            color: scheme.surfaceContainerHigh,
                                            shape: const CircleBorder(),
                                            clipBehavior: Clip.antiAlias,
                                            child: InkWell(
                                              onTap: onOpenDiscoverFeed,
                                              child: const Padding(
                                                padding: EdgeInsets.all(4),
                                                child: Icon(
                                                  Icons.add_rounded,
                                                  size: 14,
                                                ),
                                              ),
                                            ),
                                          ),
                                        ],
                                      ),
                                      const SizedBox(height: 6),
                                      for (final ws in workspaces) ...[
                                        Padding(
                                          padding: const EdgeInsets.only(
                                            bottom: 6,
                                          ),
                                          child: Material(
                                            color:
                                                controller
                                                        .bubbles
                                                        .isWorkspaceFocused &&
                                                    ws.workspaceId ==
                                                        controller
                                                            .bubbles
                                                            .selectedWorkspaceId
                                                ? scheme.primaryContainer
                                                : scheme.surfaceContainerHigh,
                                            borderRadius: BorderRadius.circular(
                                              12,
                                            ),
                                            clipBehavior: Clip.antiAlias,
                                            child: InkWell(
                                              onTap: () => onSelectWorkspace(
                                                ws.workspaceId,
                                              ),
                                              child: Padding(
                                                padding:
                                                    const EdgeInsets.symmetric(
                                                      horizontal: 8,
                                                      vertical: 7,
                                                    ),
                                                child: Row(
                                                  children: [
                                                    WorkspaceBubbleAvatar(
                                                      workspace: ws,
                                                      selected:
                                                          controller
                                                              .bubbles
                                                              .isWorkspaceFocused &&
                                                          ws.workspaceId ==
                                                              controller
                                                                  .bubbles
                                                                  .selectedWorkspaceId,
                                                      size: 26,
                                                    ),
                                                    const SizedBox(width: 8),
                                                    Expanded(
                                                      child: Text(
                                                        ws.displayTitle,
                                                        maxLines: 1,
                                                        overflow: TextOverflow
                                                            .ellipsis,
                                                        style: textTheme
                                                            .labelMedium,
                                                      ),
                                                    ),
                                                    GestureDetector(
                                                      onTap: () =>
                                                          onDismissWorkspace(
                                                            ws.workspaceId,
                                                          ),
                                                      child: Icon(
                                                        Icons.close_rounded,
                                                        size: 16,
                                                        color: scheme
                                                            .onSurfaceVariant,
                                                      ),
                                                    ),
                                                  ],
                                                ),
                                              ),
                                            ),
                                          ),
                                        ),
                                      ],
                                    ],
                                  ),
                                ),
                              ],
                            ),
                          ],
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}
