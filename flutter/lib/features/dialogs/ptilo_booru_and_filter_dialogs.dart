import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_unified_collection_filter_sheet.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/dialogs/ptilo_mirror_filter_dialog.dart'
    show showPtiloMirrorFilterSheet;
export 'package:ptilo_flutter/features/dialogs/ptilo_unified_collection_filter_sheet.dart'
    show showPtiloCollectionFilterSheet;

/// 1:1 对齐 `PtiloBooruSiteEditorDialog.kt`：Booru 站点名称、Base URL、账号与 API Key 编辑器。
Future<void> showPtiloBooruSiteEditorDialog(
  BuildContext context, {
  required String siteId,
  required String siteName,
  required PtiloSettingsStore store,
}) {
  final urlCtrl = TextEditingController(
    text: store.stringValue('booru.site.$siteId.baseUrl', ''),
  );
  final userCtrl = TextEditingController(
    text: store.stringValue('booru.site.$siteId.username', ''),
  );
  final apiKeyCtrl = TextEditingController(
    text: store.stringValue('booru.site.$siteId.apiKey', ''),
  );

  return showVenireOverlay<void>(
    context: context,
    builder: (context) => PtiloExpressiveDialogShell(
      key: const ValueKey('ptilo_booru_site_editor_dialog'),
      title: t.ptilo.edit_source_site_sitename(ph1: siteName),
      maxWidth: 460,
      footer: Row(
        mainAxisAlignment: MainAxisAlignment.end,
        children: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(),
            child: Text(t.ptilo.cancel),
          ),
          const SizedBox(width: 8),
          FilledButton(
            onPressed: () async {
              await store.setValue(
                'booru.site.$siteId.baseUrl',
                urlCtrl.text.trim(),
              );
              await store.setValue(
                'booru.site.$siteId.username',
                userCtrl.text.trim(),
              );
              await store.setValue(
                'booru.site.$siteId.apiKey',
                apiKeyCtrl.text.trim(),
              );
              if (context.mounted) Navigator.of(context).pop();
            },
            child: Text(t.ptilo.save_to_the_kotlin_backend),
          ),
        ],
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          TextField(
            controller: urlCtrl,
            decoration: InputDecoration(
              isDense: true,
              labelText: t.ptilo.site_base_url,
            ),
          ),
          const SizedBox(height: 10),
          TextField(
            controller: userCtrl,
            decoration: InputDecoration(
              isDense: true,
              labelText: t.ptilo.username_login,
            ),
          ),
          const SizedBox(height: 10),
          TextField(
            controller: apiKeyCtrl,
            obscureText: true,
            decoration: InputDecoration(
              isDense: true,
              labelText: 'API Key / Cookie',
            ),
          ),
        ],
      ),
    ),
  );
}

/// 1:1 对齐 `PtiloBooruWebVerifyDialog.kt`：Cloudflare / 盾验证 Cookie 导入弹窗。
Future<void> showPtiloBooruWebVerifyDialog(
  BuildContext context, {
  required String siteId,
  required String siteName,
  required PtiloSettingsStore store,
}) {
  final cookieCtrl = TextEditingController(
    text: store.stringValue('booru.site.$siteId.cookie', ''),
  );
  return showVenireOverlay<void>(
    context: context,
    builder: (context) => PtiloExpressiveDialogShell(
      key: const ValueKey('ptilo_booru_web_verify_dialog'),
      title: t.ptilo.shield_passing_cookie_sync_sitename(ph1: siteName),
      maxWidth: 460,
      footer: Row(
        mainAxisAlignment: MainAxisAlignment.end,
        children: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(),
            child: Text(t.ptilo.cancel),
          ),
          const SizedBox(width: 8),
          FilledButton(
            onPressed: () async {
              await store.setValue(
                'booru.site.$siteId.cookie',
                cookieCtrl.text.trim(),
              );
              if (context.mounted) Navigator.of(context).pop();
            },
            child: Text(t.ptilo.save_cookie),
          ),
        ],
      ),
      child: TextField(
        controller: cookieCtrl,
        maxLines: 4,
        decoration: InputDecoration(
          hintText: t
              .ptilo
              .paste_the_cookie_after_passing_cloudflare_verification_in_the_browser,
        ),
      ),
    ),
  );
}

/// 1:1 对齐 `54_dialog_search_filter` (`PtiloSearchFilterSheet.kt`)：
/// 直接复用 `showPtiloUnifiedSearchFilterSheet`，与局部集合筛选共享 100% 相同的面板与全部筛选能力。
Future<void> showPtiloSearchFilterSheet(
  BuildContext context,
  PtiloSettingsStore store, {
  String query = 'オリジナル',
  bool isPremium = false,
  ValueChanged<String?>? onAutoSwitchNotice,
  VoidCallback? onApply,
}) => showPtiloUnifiedSearchFilterSheet(
  context,
  store,
  query: query,
  isPremium: isPremium,
  onAutoSwitchNotice: onAutoSwitchNotice,
  onApply: onApply,
);

/// 1:1 对齐 `SharedLocalCollectionPoolSheet.kt` & `PresetRankingSettingsDialog.kt`。
Future<void> showSharedLocalCollectionPoolSheet(
  BuildContext context,
  PtiloWorkspaceController controller,
) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    title: t.ptilo.on_demand_tag_pool,
    builder: (_, scrollController) => _LocalPoolManager(
      controller: controller,
      scrollController: scrollController,
    ),
  );
}

class _LocalPoolManager extends StatefulWidget {
  const _LocalPoolManager({
    required this.controller,
    required this.scrollController,
  });

  final PtiloWorkspaceController controller;
  final ScrollController? scrollController;

  @override
  State<_LocalPoolManager> createState() => _LocalPoolManagerState();
}

class _LocalPoolManagerState extends State<_LocalPoolManager> {
  final _seed = TextEditingController();
  bool _busy = false;

  @override
  void dispose() {
    _seed.dispose();
    super.dispose();
  }

  Future<void> _run(Future<void> Function() action) async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      await action();
    } catch (_) {
      if (mounted) {
        VenireToast.show(context, t.ptilo.call_failed, tone: VenireTone.error);
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  void _create() {
    final seed = _seed.text.trim();
    if (seed.isEmpty) return;
    _run(() async {
      await widget.controller.createLocalPool(
        sourceId: 'danbooru',
        seedQuery: seed,
        name: t.ptilo.tag_pool_seed(ph1: seed),
      );
      if (mounted) _seed.clear();
    });
  }

  @override
  Widget build(BuildContext context) {
    final controller = widget.controller;
    return ListenableBuilder(
      listenable: controller,
      builder: (context, _) => ListView.builder(
        key: const ValueKey('shared_local_collection_pool_sheet'),
        controller: widget.scrollController,
        shrinkWrap: true,
        padding: const EdgeInsets.fromLTRB(20, 4, 20, 24),
        itemCount: controller.localPools.length + 1,
        itemBuilder: (context, index) {
          if (index == 0) {
            return Row(
              children: [
                Expanded(
                  child: TextField(
                    key: const ValueKey('ptilo_pool_seed_input'),
                    controller: _seed,
                    enabled: !_busy,
                    decoration: InputDecoration(
                      hintText:
                          t.ptilo.enter_a_seed_tag_e_g_ptilopsis_arknights,
                      hintMaxLines: 1,
                    ),
                    onSubmitted: (_) => _create(),
                  ),
                ),
                const SizedBox(width: 8),
                IconButton.filled(
                  key: const ValueKey('ptilo_pool_create_btn'),
                  tooltip: t.ptilo.create_tag_pool,
                  icon: const Icon(Icons.add_rounded),
                  onPressed: _busy ? null : _create,
                ),
              ],
            );
          }
          final pool = controller.localPools[index - 1];
          return ListTile(
            key: ValueKey(pool.poolId),
            contentPadding: EdgeInsets.zero,
            leading: const GlyphIcon(AppGlyphs.storage),
            title: Text(
              pool.name,
              maxLines: 2,
              overflow: TextOverflow.ellipsis,
            ),
            subtitle: Text(
              '${pool.sourceId} · ${t.ptilo.seed_pool_seedquery_status_pool_status_collected_pool_artworkcount(ph1: pool.seedQuery, ph2: pool.status, ph3: pool.artworkCount)}',
            ),
            trailing: IconButton(
              key: ValueKey('ptilo_pool_delete_${pool.poolId}'),
              tooltip: MaterialLocalizations.of(context).deleteButtonTooltip,
              icon: const Icon(Icons.delete_outline_rounded),
              onPressed: _busy
                  ? null
                  : () => _run(() => controller.deleteLocalPool(pool.poolId)),
            ),
          );
        },
      ),
    );
  }
}

/// 1:1 对齐 `BindingRecordWidgets.kt`：操作绑定与单笔手势按键录制卡片。
class PtiloBindingRecordWidget extends StatefulWidget {
  const PtiloBindingRecordWidget({
    super.key,
    required this.actionLabel,
    required this.currentBinding,
    required this.onSaveBinding,
  });

  final String actionLabel;
  final String currentBinding;
  final ValueChanged<String> onSaveBinding;

  @override
  State<PtiloBindingRecordWidget> createState() =>
      _PtiloBindingRecordWidgetState();
}

class _PtiloBindingRecordWidgetState extends State<PtiloBindingRecordWidget> {
  bool _recording = false;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      key: ValueKey('binding_record_${widget.actionLabel}'),
      dense: true,
      title: Text(widget.actionLabel),
      subtitle: Text(
        _recording
            ? t.ptilo.draw_a_trajectory_or_press_a_shortcut_key
            : t.ptilo.current_widget_currentbinding(ph1: widget.currentBinding),
      ),
      trailing: FilledButton.tonal(
        onPressed: () {
          setState(() => _recording = !_recording);
          if (!_recording) {
            widget.onSaveBinding(widget.currentBinding);
          }
        },
        child: Text(_recording ? t.ptilo.finish_recording : t.ptilo.re_record),
      ),
    );
  }
}
