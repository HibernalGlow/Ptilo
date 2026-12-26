part of 'ptilo_download_storage_panel.dart';

extension _DownloadStorageTiles on _PtiloDownloadStoragePanelState {
  Widget _buildSelectableOptionTile({
    Key? key,
    required ColorScheme scheme,
    required TextTheme tt,
    required bool selected,
    required IconData icon,
    required String title,
    required String subtitle,
    required VoidCallback? onTap,
  }) {
    final bg = selected
        ? scheme.primaryContainer.withValues(alpha: 0.72)
        : scheme.surfaceContainerHigh;
    final fg = selected ? scheme.onPrimaryContainer : scheme.onSurface;
    final subFg = selected
        ? scheme.onPrimaryContainer.withValues(alpha: 0.84)
        : scheme.onSurfaceVariant;
    return Material(
      key: key,
      color: bg,
      borderRadius: BorderRadius.circular(16),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Padding(
                padding: const EdgeInsets.only(top: 1),
                child: VenireAutoGlyphIcon.fromIconData(
                  icon,
                  size: 18,
                  color: fg,
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      title,
                      style: tt.labelLarge?.copyWith(
                        color: fg,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      subtitle,
                      style: tt.bodySmall?.copyWith(color: subFg, height: 1.35),
                    ),
                  ],
                ),
              ),
              const SizedBox(width: 8),
              Padding(
                padding: const EdgeInsets.only(top: 2),
                child: Icon(
                  selected
                      ? Icons.check_circle_rounded
                      : Icons.radio_button_unchecked_rounded,
                  size: 18,
                  color: selected ? scheme.primary : scheme.onSurfaceVariant,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildRootItem(
    BuildContext context,
    ColorScheme scheme,
    TextTheme tt,
    FreyaDownloadRootEntry root,
    bool isNarrow,
  ) {
    final badges = Wrap(
      spacing: 6,
      runSpacing: 4,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        if (!isNarrow)
          Text(
            root.label,
            style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
          ),
        VenireStageStatusChip(
          label: _kindBadge(context, root.kind),
          emphasized: root.isActive,
        ),
        if (root.isActive)
          VenireStageStatusChip(
            label: ptiloL10n(context, '当前使用', 'Active'),
            emphasized: true,
          ),
        if (!root.permissionOk)
          VenireStageStatusChip(
            label: ptiloL10n(context, '权限失效', 'Permission Lost'),
          ),
      ],
    );

    final useBtn = !root.isActive
        ? FilledButton.tonal(
            key: ValueKey('activate_root_${root.rootId}'),
            style: FilledButton.styleFrom(
              visualDensity: VisualDensity.compact,
              tapTargetSize: MaterialTapTargetSize.shrinkWrap,
            ),
            onPressed: _mutating ? null : () => _activateRoot(root),
            child: Text(ptiloL10n(context, '设为当前', 'Use')),
          )
        : null;

    return Padding(
      padding: EdgeInsets.only(bottom: isNarrow ? 8 : 6),
      child: Container(
        key: ValueKey('download_root_item_${root.rootId}'),
        padding: const EdgeInsets.all(10),
        decoration: BoxDecoration(
          color: root.isActive
              ? scheme.primaryContainer.withValues(alpha: 0.42)
              : scheme.surfaceContainerHigh,
          borderRadius: BorderRadius.circular(14),
        ),
        child: isNarrow
            ? Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    root.label,
                    style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
                  ),
                  const SizedBox(height: 4),
                  badges,
                  const SizedBox(height: 5),
                  Text(
                    root.location,
                    style: tt.bodySmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                      height: 1.35,
                    ),
                    maxLines: 3,
                    overflow: TextOverflow.ellipsis,
                  ),
                  if (root.kind == FreyaDownloadRootKind.androidSafTree ||
                      useBtn != null) ...[
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 8,
                      runSpacing: 6,
                      children: [
                        if (root.kind == FreyaDownloadRootKind.androidSafTree)
                          OutlinedButton.icon(
                            key: ValueKey('verify_saf_${root.rootId}'),
                            style: OutlinedButton.styleFrom(
                              visualDensity: VisualDensity.compact,
                              tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                            ),
                            onPressed: _mutating
                                ? null
                                : () => _verifySafHealth(root),
                            icon: const Icon(
                              Icons.verified_user_outlined,
                              size: 16,
                            ),
                            label: Text(
                              ptiloL10n(context, '检查 SAF 授权', 'Check SAF'),
                            ),
                          ),
                        ?useBtn,
                      ],
                    ),
                  ],
                ],
              )
            : Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        badges,
                        const SizedBox(height: 3),
                        Text(
                          root.location,
                          style: tt.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                          maxLines: 2,
                          overflow: TextOverflow.ellipsis,
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(width: 8),
                  if (root.kind == FreyaDownloadRootKind.androidSafTree)
                    IconButton(
                      key: ValueKey('verify_saf_${root.rootId}'),
                      tooltip: ptiloL10n(
                        context,
                        '检查 SAF 授权',
                        'Check SAF Permission',
                      ),
                      onPressed: _mutating
                          ? null
                          : () => _verifySafHealth(root),
                      icon: const Icon(Icons.verified_user_outlined, size: 18),
                    ),
                  ?useBtn,
                ],
              ),
      ),
    );
  }

  Widget _buildNomediaItem(
    BuildContext context,
    ColorScheme scheme,
    TextTheme tt,
    FreyaNomediaEntry entry,
    bool isNarrow,
  ) {
    final iconWidget = Icon(
      entry.locked
          ? Icons.lock_rounded
          : (entry.hasNomedia
                ? Icons.visibility_off_rounded
                : Icons.photo_library_rounded),
      size: 18,
      color: entry.locked ? scheme.onSurfaceVariant : scheme.primary,
    );
    final trailing = entry.locked
        ? VenireStageStatusChip(
            label: ptiloL10n(context, '已锁定隐藏', 'Locked Hidden'),
          )
        : FilterChip(
            key: ValueKey('nomedia_toggle_${entry.path}'),
            visualDensity: isNarrow
                ? VisualDensity.compact
                : VisualDensity.standard,
            selected: entry.hasNomedia,
            label: Text(
              entry.hasNomedia
                  ? ptiloL10n(context, '已从相册隐藏', 'Hidden')
                  : ptiloL10n(context, '相册可见', 'Visible'),
            ),
            onSelected: _mutating
                ? null
                : (hidden) => _toggleNomedia(entry, hidden),
          );

    return Padding(
      padding: EdgeInsets.only(bottom: isNarrow ? 8 : 6),
      child: Container(
        key: ValueKey('nomedia_entry_${entry.role}_${entry.path}'),
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
        decoration: BoxDecoration(
          color: scheme.surfaceContainerHigh,
          borderRadius: BorderRadius.circular(12),
        ),
        child: isNarrow
            ? Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      iconWidget,
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          _nomediaRoleLabel(context, entry.role),
                          style: tt.labelMedium?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                      const SizedBox(width: 6),
                      trailing,
                    ],
                  ),
                  const SizedBox(height: 5),
                  Text(
                    entry.path,
                    style: tt.bodySmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                      height: 1.35,
                    ),
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                  ),
                ],
              )
            : Row(
                children: [
                  iconWidget,
                  const SizedBox(width: 10),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          _nomediaRoleLabel(context, entry.role),
                          style: tt.labelMedium?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        Text(
                          entry.path,
                          style: tt.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(width: 8),
                  trailing,
                ],
              ),
      ),
    );
  }
}
