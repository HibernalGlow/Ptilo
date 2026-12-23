import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 写前规则冲突弹窗的用户裁决结果。
enum PtiloTagConflictResolution {
  /// 保留新规则并移除冲突的既有规则。
  keepIncomingReplaceExisting,

  /// 保留既有规则，放弃本次写入。
  keepExistingCancelIncoming,

  /// 同时保留新旧规则。
  keepBoth,

  /// 取消操作。
  cancel,
}

/// 展示由 Rust `mute.check_conflicts` 返回的两层规则冲突裁决弹窗。
Future<PtiloTagConflictResolution> showPtiloTagConflictDialog(
  BuildContext context, {
  required String incomingTag,
  required bool incomingAllow,
  required bool incomingIsRegex,
  required List<PtiloTagConflictHit> hits,
}) async {
  if (hits.isEmpty) return PtiloTagConflictResolution.keepBoth;
  final result = await showVenireFloatingDialog<PtiloTagConflictResolution>(
    context: context,
    child: _PtiloTagConflictDialogBody(
      incomingTag: incomingTag,
      incomingAllow: incomingAllow,
      incomingIsRegex: incomingIsRegex,
      hits: hits,
    ),
  );
  return result ?? PtiloTagConflictResolution.cancel;
}

class _PtiloTagConflictDialogBody extends StatelessWidget {
  const _PtiloTagConflictDialogBody({
    required this.incomingTag,
    required this.incomingAllow,
    required this.incomingIsRegex,
    required this.hits,
  });

  final String incomingTag;
  final bool incomingAllow;
  final bool incomingIsRegex;
  final List<PtiloTagConflictHit> hits;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    final hasCrossList = hits.any((h) => !h.sameList);
    final hasDirect = hits.any((h) => h.isDirectConflict);
    final leftKeep = hits.first.recommendedLeftKeep;

    // 跨名单时左按钮恒定代表「保留黑名单」；同名单时左按钮代表「替换旧规则」。
    final String leftLabel;
    final PtiloTagConflictResolution leftResolution;
    final String rightLabel;
    final PtiloTagConflictResolution rightResolution;

    if (hasCrossList) {
      if (leftKeep == 'existing') {
        // 新增白名单撞上黑名单：左 = 保留黑名单（放弃新增），右 = 改用白名单（替换黑名单）
        leftLabel = ptiloL10n(context, '保留黑名单', 'Keep Blocklist');
        leftResolution = PtiloTagConflictResolution.keepExistingCancelIncoming;
        rightLabel = ptiloL10n(context, '改用白名单', 'Use Allowlist');
        rightResolution = PtiloTagConflictResolution.keepIncomingReplaceExisting;
      } else {
        // 新增黑名单撞上白名单：左 = 改用黑名单（替换白名单），右 = 保留白名单（放弃新增）
        leftLabel = ptiloL10n(context, '改用黑名单', 'Use Blocklist');
        leftResolution = PtiloTagConflictResolution.keepIncomingReplaceExisting;
        rightLabel = ptiloL10n(context, '保留白名单', 'Keep Allowlist');
        rightResolution = PtiloTagConflictResolution.keepExistingCancelIncoming;
      }
    } else {
      leftLabel = ptiloL10n(context, '替换旧规则', 'Replace Existing');
      leftResolution = PtiloTagConflictResolution.keepIncomingReplaceExisting;
      rightLabel = ptiloL10n(context, '保留旧规则', 'Keep Existing');
      rightResolution = PtiloTagConflictResolution.keepExistingCancelIncoming;
    }

    final title = hasDirect
        ? ptiloL10n(context, '检测到标签规则冲突', 'Tag Rule Conflict')
        : ptiloL10n(context, '检测到重叠标签规则', 'Overlapping Tag Rules');
    final listName = incomingAllow
        ? ptiloL10n(context, '白名单', 'Allowlist')
        : ptiloL10n(context, '黑名单', 'Blocklist');

    return VenireDialogShell(
      key: const ValueKey('ptilo_tag_conflict_dialog'),
      title: title,
      icon: hasDirect ? Icons.warning_amber_rounded : Icons.compare_arrows_rounded,
      maxWidth: 460,
      actions: [
        TextButton(
          key: const ValueKey('ptilo_tag_conflict_cancel_btn'),
          onPressed: () =>
              Navigator.of(context).pop(PtiloTagConflictResolution.cancel),
          child: Text(ptiloL10n(context, '取消', 'Cancel')),
        ),
        TextButton(
          key: const ValueKey('ptilo_tag_conflict_keep_both_btn'),
          onPressed: () =>
              Navigator.of(context).pop(PtiloTagConflictResolution.keepBoth),
          child: Text(ptiloL10n(context, '同时保留', 'Keep Both')),
        ),
        OutlinedButton(
          key: const ValueKey('ptilo_tag_conflict_left_btn'),
          onPressed: () => Navigator.of(context).pop(leftResolution),
          child: Text(leftLabel),
        ),
        FilledButton(
          key: const ValueKey('ptilo_tag_conflict_right_btn'),
          onPressed: () => Navigator.of(context).pop(rightResolution),
          child: Text(rightLabel),
        ),
      ],
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            ptiloL10n(
              context,
              '准备加入$listName的规则与以下 ${hits.length} 条既有规则存在${hasDirect ? '冲突' : '重叠'}：',
              'Adding to $listName conflicts with ${hits.length} existing rule(s):',
            ),
            style: tt.bodyMedium?.copyWith(color: scheme.onSurfaceVariant),
          ),
          const SizedBox(height: 10),
          _ruleSummaryRow(
            context,
            label: ptiloL10n(context, '新规则', 'Incoming'),
            tag: incomingTag,
            isAllow: incomingAllow,
            isRegex: incomingIsRegex,
          ),
          const SizedBox(height: 10),
          ConstrainedBox(
            constraints: const BoxConstraints(maxHeight: 220),
            child: ListView.separated(
              shrinkWrap: true,
              itemCount: hits.length,
              separatorBuilder: (_, _) => const SizedBox(height: 6),
              itemBuilder: (context, index) {
                final hit = hits[index];
                final badgeBg = hit.isDirectConflict
                    ? scheme.errorContainer
                    : scheme.tertiaryContainer;
                final badgeFg = hit.isDirectConflict
                    ? scheme.onErrorContainer
                    : scheme.onTertiaryContainer;
                final levelText = hit.isDirectConflict
                    ? ptiloL10n(context, '直接命中', 'Direct Hit')
                    : ptiloL10n(context, '语义重叠', 'Overlap');
                final scopeText = hit.sameList
                    ? ptiloL10n(context, '同名单', 'Same list')
                    : (hit.existingAllow
                          ? ptiloL10n(context, '既有白名单', 'Existing Allow')
                          : ptiloL10n(context, '既有黑名单', 'Existing Block'));
                return Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 8,
                  ),
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainerHigh.withValues(alpha: 0.65),
                    borderRadius: BorderRadius.circular(12),
                    border: Border.all(
                      color: scheme.outlineVariant.withValues(alpha: 0.38),
                    ),
                  ),
                  child: Row(
                    children: [
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Row(
                              children: [
                                Flexible(
                                  child: Text(
                                    hit.existingTag,
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: tt.labelLarge?.copyWith(
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                ),
                                if (hit.existingIsRegex) ...[
                                  const SizedBox(width: 6),
                                  _miniBadge(
                                    context,
                                    ptiloL10n(context, '正则', 'Regex'),
                                    scheme.secondaryContainer,
                                    scheme.onSecondaryContainer,
                                  ),
                                ],
                              ],
                            ),
                            const SizedBox(height: 2),
                            Text(
                              scopeText,
                              style: tt.labelSmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(width: 8),
                      _miniBadge(context, levelText, badgeBg, badgeFg),
                    ],
                  ),
                );
              },
            ),
          ),
        ],
      ),
    );
  }

  Widget _ruleSummaryRow(
    BuildContext context, {
    required String label,
    required String tag,
    required bool isAllow,
    required bool isRegex,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
      decoration: BoxDecoration(
        color: isAllow
            ? scheme.primaryContainer.withValues(alpha: 0.45)
            : scheme.errorContainer.withValues(alpha: 0.45),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Row(
        children: [
          Text(
            label,
            style: tt.labelSmall?.copyWith(
              color: scheme.onSurfaceVariant,
              fontWeight: FontWeight.w600,
            ),
          ),
          const SizedBox(width: 8),
          Expanded(
            child: Text(
              tag,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w700),
            ),
          ),
          if (isRegex)
            _miniBadge(
              context,
              ptiloL10n(context, '正则', 'Regex'),
              scheme.secondaryContainer,
              scheme.onSecondaryContainer,
            ),
        ],
      ),
    );
  }

  Widget _miniBadge(
    BuildContext context,
    String text,
    Color bg,
    Color fg,
  ) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        text,
        style: Theme.of(context).textTheme.labelSmall?.copyWith(
          color: fg,
          fontWeight: FontWeight.w700,
        ),
      ),
    );
  }
}
