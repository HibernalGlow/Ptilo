import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 收藏整理与 Agent 工作台弹窗：
/// - 标签页 0：本地私有标签（Layer 3 持久同步，绝不提交远端 API）；
/// - 标签页 1：Agent Dry-Run 预览、远端标签安全守卫（拦截纯译名）、确认授权执行；
/// - 标签页 2：操作审计记录、失败重试与一键回滚。
Future<void> showPtiloBookmarkOrganizeSheet(
  BuildContext context, {
  required PtiloCoreClient client,
  required String sourceId,
  String? service,
  required List<String> workIds,
  String? initialWorkTitle,
}) {
  final ids = workIds
      .map((e) => e.trim())
      .where((e) => e.isNotEmpty)
      .toList(growable: false);
  return showVenireDialog<void>(
    context: context,
    title: context.t.ptilo.bookmark_org_sheet_title,
    subtitle: context.t.ptilo.bookmark_org_work_count(
      count: ids.length,
      source: service?.isNotEmpty == true ? '$sourceId/$service' : sourceId,
    ),
    icon: Icons.auto_fix_high_rounded,
    maxWidth: 640,
    builder: (dialogCtx) => _BookmarkOrganizeBody(
      dialogContext: dialogCtx,
      client: client,
      sourceId: sourceId,
      service: service,
      workIds: ids,
      initialWorkTitle: initialWorkTitle,
    ),
  );
}

class _BookmarkOrganizeBody extends StatefulWidget {
  const _BookmarkOrganizeBody({
    required this.dialogContext,
    required this.client,
    required this.sourceId,
    required this.service,
    required this.workIds,
    required this.initialWorkTitle,
  });

  final BuildContext dialogContext;
  final PtiloCoreClient client;
  final String sourceId;
  final String? service;
  final List<String> workIds;
  final String? initialWorkTitle;

  @override
  State<_BookmarkOrganizeBody> createState() => _BookmarkOrganizeBodyState();
}

class _BookmarkOrganizeBodyState extends State<_BookmarkOrganizeBody> {
  final _localTagCtrl = TextEditingController();
  final _agentAddCtrl = TextEditingController();
  final _agentRemoveCtrl = TextEditingController();

  int _tab = 0;
  bool _busy = false;
  late String _targetScope;
  String _resolutionMode = 'strict_raw';
  bool _confirmed = false;
  String? _statusMessage;
  bool _statusIsError = false;

  PtiloUnifiedBookmarkInspect? _inspected;
  PtiloAgentPlanResult? _plan;
  List<PtiloAgentPlanSummary> _plans = const [];

  bool get _isPixiv => widget.sourceId.trim().toLowerCase() == 'pixiv';

  @override
  void initState() {
    super.initState();
    _targetScope = _isPixiv ? 'remote_bookmark_tags' : 'local_tags';
    _loadInitial();
  }

  @override
  void dispose() {
    _localTagCtrl.dispose();
    _agentAddCtrl.dispose();
    _agentRemoveCtrl.dispose();
    super.dispose();
  }

  List<String> _parseTags(String raw) => raw
      .split(RegExp(r'[,，\n]+'))
      .map((e) => e.trim())
      .where((e) => e.isNotEmpty)
      .toList(growable: false);

  Future<void> _loadInitial() async {
    setState(() {
      _busy = true;
      _statusMessage = null;
    });
    try {
      PtiloUnifiedBookmarkInspect? inspected;
      if (widget.workIds.isNotEmpty) {
        inspected = await widget.client.inspectUnifiedBookmark(
          source: widget.sourceId,
          service: widget.service,
          workId: widget.workIds.first,
        );
      }
      final plans = await widget.client.listBookmarkOrganizePlans(limit: 20);
      if (!mounted) return;
      setState(() {
        _inspected = inspected;
        _plans = plans;
        _busy = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = e.toString();
        _statusIsError = true;
        _busy = false;
      });
    }
  }

  Future<void> _patchLocal({
    List<String> addTags = const [],
    List<String> removeTags = const [],
  }) async {
    if (widget.workIds.isEmpty) return;
    setState(() {
      _busy = true;
      _statusMessage = null;
    });
    try {
      await widget.client.patchBookmarkLocalTags(
        source: widget.sourceId,
        service: widget.service,
        workId: widget.workIds.first,
        addTags: addTags,
        removeTags: removeTags,
      );
      _localTagCtrl.clear();
      await _loadInitial();
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = e.toString();
        _statusIsError = true;
        _busy = false;
      });
    }
  }

  Future<void> _previewPlan() async {
    final adds = _parseTags(_agentAddCtrl.text);
    final removes = _parseTags(_agentRemoveCtrl.text);
    if (widget.workIds.isEmpty) return;
    setState(() {
      _busy = true;
      _confirmed = false;
      _statusMessage = null;
    });
    try {
      final plan = await widget.client.createBookmarkOrganizePlan(
        source: widget.sourceId,
        service: widget.service,
        workIds: widget.workIds,
        targetScope: _targetScope,
        tagResolutionMode: _resolutionMode,
        addTags: adds,
        removeTags: removes,
      );
      if (!mounted) return;
      setState(() {
        _plan = plan;
        _busy = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = e.toString();
        _statusIsError = true;
        _busy = false;
      });
    }
  }

  Future<void> _applyPlan() async {
    final plan = _plan;
    if (plan == null || plan.isBlocked || !_confirmed) return;
    final l10n = context.t.ptilo;
    setState(() {
      _busy = true;
      _statusMessage = null;
    });
    try {
      final rep = await widget.client.applyBookmarkOrganizePlan(
        planId: plan.planId,
        expectedPlanHash: plan.planHash,
        confirmedByUser: true,
        idempotencyKey: 'ui_${plan.planId}_${plan.planHash}',
      );
      if (!mounted) return;
      setState(() {
        _statusMessage = l10n.bookmark_org_applied_summary(
          ok: rep.succeededCount,
          skip: rep.skippedIdempotentCount,
          fail: rep.failedCount,
        );
        _statusIsError = rep.failedCount > 0;
      });
      await _loadInitial();
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = e.toString();
        _statusIsError = true;
        _busy = false;
      });
    }
  }

  Future<void> _rollbackPlan(String planId) async {
    final l10n = context.t.ptilo;
    setState(() {
      _busy = true;
      _statusMessage = null;
    });
    try {
      final rep = await widget.client.rollbackBookmarkOrganizePlan(
        planId: planId,
        confirmedByUser: true,
      );
      if (!mounted) return;
      setState(() {
        _statusMessage = l10n.bookmark_org_rollback_done(
          ok: rep.rolledBackCount,
          fail: rep.failedCount,
        );
        _statusIsError = rep.failedCount > 0;
      });
      await _loadInitial();
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = e.toString();
        _statusIsError = true;
        _busy = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.t.ptilo;
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (_busy) const LinearProgressIndicator(),
        if (_statusMessage != null) ...[
          const SizedBox(height: 8),
          Text(
            _statusMessage!,
            style: tt.bodySmall?.copyWith(
              color: _statusIsError ? scheme.error : scheme.primary,
              fontWeight: FontWeight.w600,
            ),
          ),
        ],
        const SizedBox(height: 8),
        SegmentedButton<int>(
          key: const ValueKey('ptilo_org_tabs'),
          segments: [
            ButtonSegment(
              value: 0,
              icon: const Icon(Icons.label_outline_rounded, size: 16),
              label: Text(l10n.bookmark_org_tab_local),
            ),
            ButtonSegment(
              value: 1,
              icon: const Icon(Icons.auto_fix_high_rounded, size: 16),
              label: Text(l10n.bookmark_org_tab_agent),
            ),
            ButtonSegment(
              value: 2,
              icon: const Icon(Icons.receipt_long_rounded, size: 16),
              label: Text(l10n.bookmark_org_tab_audit),
            ),
          ],
          selected: {_tab},
          onSelectionChanged: (s) => setState(() => _tab = s.first),
        ),
        const SizedBox(height: 12),
        if (_tab == 0) _buildLocalTab(context),
        if (_tab == 1) _buildAgentTab(context),
        if (_tab == 2) _buildAuditTab(context),
        const SizedBox(height: 12),
        Align(
          alignment: Alignment.centerRight,
          child: FilledButton.tonal(
            onPressed: () => Navigator.of(widget.dialogContext).pop(),
            child: Text(l10n.tag_dict_close),
          ),
        ),
      ],
    );
  }

  Widget _buildLocalTab(BuildContext context) {
    final l10n = context.t.ptilo;
    final tt = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    final tokens = context.venireTokens;
    final inspect = _inspected;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (widget.initialWorkTitle != null &&
            widget.initialWorkTitle!.isNotEmpty) ...[
          Text(
            widget.initialWorkTitle!,
            style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700),
          ),
          const SizedBox(height: 8),
        ],
        Text(
          l10n.bookmark_org_remote_tags_readonly,
          style: tt.labelMedium?.copyWith(color: scheme.onSurfaceVariant),
        ),
        const SizedBox(height: 6),
        if (inspect == null || inspect.remoteTags.isEmpty)
          Text(
            l10n.bookmark_org_empty_tags,
            style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
          )
        else
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              for (final tr in inspect.translatedTags)
                Chip(
                  visualDensity: VisualDensity.compact,
                  label: Text(
                    tr.displayName == null
                        ? tr.rawTag
                        : '${tr.rawTag} (${tr.displayName})',
                  ),
                ),
            ],
          ),
        const VenireDivider(),
        Text(
          l10n.bookmark_org_local_tags_title,
          style: tt.labelMedium?.copyWith(color: scheme.onSurfaceVariant),
        ),
        const SizedBox(height: 6),
        if (inspect == null || inspect.localTags.isEmpty)
          Text(
            l10n.bookmark_org_empty_tags,
            style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
          )
        else
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              for (final lt in inspect.localTags)
                InputChip(
                  key: ValueKey('ptilo_org_local_chip_$lt'),
                  label: Text(lt),
                  onDeleted: _busy ? null : () => _patchLocal(removeTags: [lt]),
                ),
            ],
          ),
        const SizedBox(height: 10),
        Row(
          children: [
            Expanded(
              child: TextField(
                key: const ValueKey('ptilo_org_local_tag_field'),
                controller: _localTagCtrl,
                enabled: !_busy,
                decoration: InputDecoration(
                  hintText: l10n.bookmark_org_add_local_hint,
                  border: const OutlineInputBorder(),
                  isDense: true,
                ),
                onSubmitted: (_) {
                  final v = _localTagCtrl.text.trim();
                  if (v.isNotEmpty) _patchLocal(addTags: [v]);
                },
              ),
            ),
            const SizedBox(width: 8),
            FilledButton.tonalIcon(
              key: const ValueKey('ptilo_org_add_local_btn'),
              onPressed: _busy
                  ? null
                  : () {
                      final v = _localTagCtrl.text.trim();
                      if (v.isNotEmpty) _patchLocal(addTags: [v]);
                    },
              icon: const Icon(Icons.add_rounded, size: 16),
              label: Text(l10n.bookmark_org_add_btn),
            ),
          ],
        ),
        if (inspect != null) ...[
          const SizedBox(height: 8),
          VenireSurfaceCard(
            variant: VenireSurfaceVariant.outlined,
            borderRadius: tokens.cardRadius,
            padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
            child: Text(
              '${inspect.source} · #${inspect.workId} · ${inspect.stateSource}',
              style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
          ),
        ],
      ],
    );
  }

  Widget _buildAgentTab(BuildContext context) {
    final l10n = context.t.ptilo;
    final tt = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    final tokens = context.venireTokens;
    final plan = _plan;
    final supportsRemoteFav = !_isPixiv && (_inspected?.remoteSyncSupported == true);

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(
          l10n.bookmark_org_target_scope,
          style: tt.labelMedium?.copyWith(color: scheme.onSurfaceVariant),
        ),
        const SizedBox(height: 6),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            if (_isPixiv)
              ChoiceChip(
                key: const ValueKey('ptilo_org_scope_remote_bookmark_tags'),
                label: Text(l10n.bookmark_org_scope_remote_tags),
                selected: _targetScope == 'remote_bookmark_tags',
                onSelected: (_) => setState(() {
                  _targetScope = 'remote_bookmark_tags';
                  _plan = null;
                }),
              ),
            ChoiceChip(
              key: const ValueKey('ptilo_org_scope_local_tags'),
              label: Text(l10n.bookmark_org_scope_local_tags),
              selected: _targetScope == 'local_tags',
              onSelected: (_) => setState(() {
                _targetScope = 'local_tags';
                _plan = null;
              }),
            ),
            if (supportsRemoteFav)
              ChoiceChip(
                key: const ValueKey('ptilo_org_scope_remote_favorite'),
                label: Text(l10n.bookmark_org_scope_remote_favorite),
                selected: _targetScope == 'remote_favorite',
                onSelected: (_) => setState(() {
                  _targetScope = 'remote_favorite';
                  _plan = null;
                }),
              ),
          ],
        ),
        if (_targetScope == 'remote_bookmark_tags') ...[
          const SizedBox(height: 10),
          Text(
            l10n.bookmark_org_resolution_mode,
            style: tt.labelMedium?.copyWith(color: scheme.onSurfaceVariant),
          ),
          const SizedBox(height: 6),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              ChoiceChip(
                key: const ValueKey('ptilo_org_mode_strict_raw'),
                label: Text(l10n.bookmark_org_mode_strict),
                selected: _resolutionMode == 'strict_raw',
                onSelected: (_) => setState(() => _resolutionMode = 'strict_raw'),
              ),
              ChoiceChip(
                key: const ValueKey('ptilo_org_mode_resolve_to_canonical'),
                label: Text(l10n.bookmark_org_mode_canonical),
                selected: _resolutionMode == 'resolve_to_canonical',
                onSelected: (_) =>
                    setState(() => _resolutionMode = 'resolve_to_canonical'),
              ),
            ],
          ),
        ],
        const SizedBox(height: 10),
        TextField(
          key: const ValueKey('ptilo_org_agent_add_field'),
          controller: _agentAddCtrl,
          enabled: !_busy,
          decoration: InputDecoration(
            labelText: l10n.bookmark_org_add_tags_input,
            border: const OutlineInputBorder(),
            isDense: true,
          ),
        ),
        const SizedBox(height: 8),
        TextField(
          key: const ValueKey('ptilo_org_agent_remove_field'),
          controller: _agentRemoveCtrl,
          enabled: !_busy,
          decoration: InputDecoration(
            labelText: l10n.bookmark_org_remove_tags_input,
            border: const OutlineInputBorder(),
            isDense: true,
          ),
        ),
        const SizedBox(height: 10),
        FilledButton.tonalIcon(
          key: const ValueKey('ptilo_org_preview_plan_btn'),
          onPressed: _busy ? null : _previewPlan,
          icon: const Icon(Icons.preview_rounded, size: 16),
          label: Text(l10n.bookmark_org_preview_plan),
        ),
        if (plan != null) ...[
          const SizedBox(height: 12),
          if (plan.isBlocked)
            Container(
              key: const ValueKey('ptilo_org_guard_blocked_banner'),
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: scheme.errorContainer,
                borderRadius: tokens.cardRadius,
                border: Border.all(color: scheme.error),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Icon(
                        Icons.gpp_maybe_rounded,
                        color: scheme.onErrorContainer,
                        size: 18,
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          l10n.bookmark_org_guard_blocked_title,
                          style: tt.titleSmall?.copyWith(
                            color: scheme.onErrorContainer,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 4),
                  Text(
                    l10n.bookmark_org_guard_blocked_hint,
                    style: tt.bodySmall?.copyWith(
                      color: scheme.onErrorContainer,
                    ),
                  ),
                  for (final w in plan.displayTagWarnings) ...[
                    const SizedBox(height: 6),
                    Text(
                      '${w.input} → ${w.warning}',
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onErrorContainer,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                    if (w.candidates.isNotEmpty)
                      Text(
                        l10n.bookmark_org_guard_candidates(
                          candidates: w.candidates.join(', '),
                        ),
                        style: tt.labelSmall?.copyWith(
                          color: scheme.onErrorContainer,
                        ),
                      ),
                  ],
                ],
              ),
            ),
          const SizedBox(height: 8),
          Text(
            l10n.bookmark_org_plan_hash(
              hash: plan.planHash.length > 12
                  ? plan.planHash.substring(0, 12)
                  : plan.planHash,
            ),
            style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
          ),
          const SizedBox(height: 6),
          for (final item in plan.items)
            Padding(
              padding: const EdgeInsets.only(bottom: 6),
              child: VenireSurfaceCard(
                variant: VenireSurfaceVariant.outlined,
                borderRadius: tokens.cardRadius,
                padding: const EdgeInsets.all(10),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      '#${item.workId} · ${item.resolutionStatus}',
                      style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      l10n.bookmark_org_diff_after(
                        add: item.resolvedAdd.isEmpty
                            ? '-'
                            : item.resolvedAdd.join(', '),
                        remove: item.resolvedRemove.isEmpty
                            ? '-'
                            : item.resolvedRemove.join(', '),
                      ),
                      style: tt.bodySmall,
                    ),
                  ],
                ),
              ),
            ),
          CheckboxListTile(
            key: const ValueKey('ptilo_org_confirm_checkbox'),
            dense: true,
            contentPadding: EdgeInsets.zero,
            title: Text(l10n.bookmark_org_confirm_checkbox),
            value: _confirmed,
            onChanged: (_busy || plan.isBlocked)
                ? null
                : (v) => setState(() => _confirmed = v ?? false),
          ),
          const SizedBox(height: 6),
          FilledButton.icon(
            key: const ValueKey('ptilo_org_apply_btn'),
            onPressed: (_busy || plan.isBlocked || !_confirmed)
                ? null
                : _applyPlan,
            icon: const Icon(Icons.check_circle_rounded, size: 16),
            label: Text(l10n.bookmark_org_apply_btn),
          ),
        ],
      ],
    );
  }

  Widget _buildAuditTab(BuildContext context) {
    final l10n = context.t.ptilo;
    final tt = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    final tokens = context.venireTokens;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Align(
          alignment: Alignment.centerRight,
          child: OutlinedButton.icon(
            key: const ValueKey('ptilo_org_refresh_audit_btn'),
            onPressed: _busy ? null : _loadInitial,
            icon: const Icon(Icons.refresh_rounded, size: 16),
            label: Text(l10n.bookmark_org_refresh_logs),
          ),
        ),
        const SizedBox(height: 8),
        if (_plans.isEmpty)
          Text(
            l10n.bookmark_org_no_logs,
            style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
          )
        else
          for (final p in _plans)
            Padding(
              padding: const EdgeInsets.only(bottom: 8),
              child: VenireSurfaceCard(
                variant: VenireSurfaceVariant.outlined,
                borderRadius: tokens.cardRadius,
                padding: const EdgeInsets.all(10),
                child: Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            '${p.targetScope} · ${p.status}',
                            style: tt.titleSmall?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          Text(
                            '${p.planId} · ${p.sourceId}',
                            style: tt.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    if (p.status == 'APPLIED' || p.status == 'PARTIAL_FAILED')
                      OutlinedButton.icon(
                        key: ValueKey('ptilo_org_rollback_${p.planId}'),
                        onPressed: _busy ? null : () => _rollbackPlan(p.planId),
                        icon: const Icon(Icons.undo_rounded, size: 16),
                        label: Text(l10n.bookmark_org_rollback_btn),
                      ),
                  ],
                ),
              ),
            ),
      ],
    );
  }
}
