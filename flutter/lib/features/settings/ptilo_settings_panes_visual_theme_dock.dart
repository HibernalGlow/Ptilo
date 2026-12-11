part of 'ptilo_settings_panes_visual.dart';

/// 「主题与配色」页内的 Dock 形态快捷卡：三形态选择 + 实时结构预览。
///
/// 与「导航与气泡 → Dock 与形态」读写同一组键
/// （`navigation.dock.style` / `navigation.dock.desktopStyle`），两处始终同步。
extension _PtiloVisualSettingsThemeDockShortcut
    on _PtiloVisualSettingsDetailPaneState {
  Widget _buildThemeDockShortcutCard(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final isMobile = MediaQuery.sizeOf(context).width < 600;
    final dockStyle = PtiloDockStyle.fromStorage(
      settingsStore.stringValue('navigation.dock.style', 'FLOATING_BOTTOM'),
    );
    final desktopStyle = settingsStore.stringValue(
      'navigation.dock.desktopStyle',
      'SIDE_RAIL',
    );
    final railStyle = settingsStore.stringValue(
      'navigation.sideRailStyle',
      'FLOATING_ISLAND',
    );
    final bubblesOn = settingsStore.boolValue(
      'navigation.quickReviewInBubble',
      true,
    );

    void select(PtiloDockStyle style, String desktop) {
      settingsStore.setValue('navigation.dock.style', style.storageValue);
      settingsStore.setValue('navigation.dock.desktopStyle', desktop);
    }

    final floatingSelected = isMobile
        ? dockStyle == PtiloDockStyle.floatingBottom
        : dockStyle == PtiloDockStyle.floatingBottom &&
              desktopStyle == 'FLOATING_BOTTOM';
    final islandSelected = isMobile
        ? dockStyle == PtiloDockStyle.sideRail
        : dockStyle != PtiloDockStyle.dockedBottom &&
              desktopStyle == 'SIDE_RAIL';

    return M3ECard(
      key: const ValueKey('ptilo_theme_dock_shortcut'),
      variant: M3ECardVariant.filled,
      color: ptiloSettingsCardBackground(scheme),
      borderRadius: BorderRadius.circular(24),
      elevation: 0,
      padding: const EdgeInsets.all(14),
      child: Material(
        type: MaterialType.transparency,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              ptiloL10n(context, 'Dock 形态与实时预览', 'Dock Shape & Live Preview'),
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: tt.labelLarge?.copyWith(
                color: scheme.primary,
                fontWeight: FontWeight.w800,
              ),
            ),
            const SizedBox(height: 2),
            Text(
              ptiloL10n(
                context,
                '点选即生效，与「导航与气泡」同步',
                'Applies instantly; synced with Navigation settings',
              ),
              maxLines: 2,
              overflow: TextOverflow.ellipsis,
              style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 10),
            _NavLiveStructureWireframe(
              scheme: scheme,
              tt: tt,
              isMobile: isMobile,
              dockStyle: dockStyle,
              railStyle: railStyle,
              sidebarExpanded: sidebarExpanded,
              bubblesOn: bubblesOn,
            ),
            const SizedBox(height: 10),
            IntrinsicHeight(
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Expanded(
                    child: _DockMorphCard(
                      key: const ValueKey('theme_dock_floating_pill'),
                      title: ptiloL10n(context, '悬浮胶囊', 'Floating Pill'),
                      subtitle: ptiloL10n(context, '漂浮在内容上方', 'Over content'),
                      selected: floatingSelected,
                      morphKind: _DockMorphKind.floatingPill,
                      onTap: () => select(
                        PtiloDockStyle.floatingBottom,
                        'FLOATING_BOTTOM',
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: _DockMorphCard(
                      key: const ValueKey('theme_dock_bottom_bar'),
                      title: ptiloL10n(context, '底部通栏', 'Bottom Bar'),
                      subtitle: ptiloL10n(context, '全宽贴底', 'Full width'),
                      selected: dockStyle == PtiloDockStyle.dockedBottom,
                      morphKind: _DockMorphKind.bottomBar,
                      onTap: () => select(
                        PtiloDockStyle.dockedBottom,
                        'DOCKED_BOTTOM',
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: _DockMorphCard(
                      key: const ValueKey('theme_dock_side_island'),
                      title: ptiloL10n(context, '导航岛', 'Island'),
                      subtitle: ptiloL10n(context, '平板/桌面左侧', 'Tablet/desktop'),
                      selected: islandSelected,
                      morphKind: _DockMorphKind.sideIsland,
                      onTap: () => select(PtiloDockStyle.sideRail, 'SIDE_RAIL'),
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
