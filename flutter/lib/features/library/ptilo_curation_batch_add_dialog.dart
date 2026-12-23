import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

/// 批量加入画单弹窗：单作品自动预勾选已归属画单，支持即时新建画单并返回聚合结果。
Future<({int added, int skipped, int folderCount})?>
showPtiloCurationBatchAddDialog({
  required BuildContext context,
  required PtiloCoreClient client,
  required List<PtiloCurationItem> items,
}) {
  return showDialog<({int added, int skipped, int folderCount})>(
    context: context,
    builder: (ctx) => _PtiloCurationBatchAddDialog(
      client: client,
      items: items,
    ),
  );
}

class _PtiloCurationBatchAddDialog extends StatefulWidget {
  const _PtiloCurationBatchAddDialog({
    required this.client,
    required this.items,
  });

  final PtiloCoreClient client;
  final List<PtiloCurationItem> items;

  @override
  State<_PtiloCurationBatchAddDialog> createState() =>
      _PtiloCurationBatchAddDialogState();
}

class _PtiloCurationBatchAddDialogState
    extends State<_PtiloCurationBatchAddDialog> {
  final TextEditingController _newFolderCtrl = TextEditingController();
  List<PtiloCurationFolder> _folders = const [];
  final Set<String> _selectedIds = <String>{};
  bool _loading = true;
  bool _saving = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _newFolderCtrl.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    final folders = await widget.client.listCurationFolders();
    if (widget.items.length == 1) {
      final only = widget.items.first;
      final memberships = await widget.client.getWorkCurationMemberships(
        sourceId: only.sourceId,
        workId: only.workId,
      );
      _selectedIds.addAll(memberships);
    }
    if (!mounted) return;
    setState(() {
      _folders = folders;
      _loading = false;
    });
  }

  Future<void> _quickCreate() async {
    final name = _newFolderCtrl.text.trim();
    if (name.isEmpty) return;
    final created = await widget.client.createCurationFolder(name: name);
    _newFolderCtrl.clear();
    if (!mounted) return;
    setState(() {
      _folders = [created, ..._folders];
      _selectedIds.add(created.id);
    });
  }

  Future<void> _confirm() async {
    if (_selectedIds.isEmpty) {
      Navigator.pop(context, (added: 0, skipped: 0, folderCount: 0));
      return;
    }
    setState(() => _saving = true);
    var totalAdded = 0;
    var totalSkipped = 0;
    for (final fid in _selectedIds) {
      final res = await widget.client.batchAddCurationItems(
        folderId: fid,
        items: widget.items,
      );
      totalAdded += res.added;
      totalSkipped += res.skipped;
    }
    if (!mounted) return;
    Navigator.pop(context, (
      added: totalAdded,
      skipped: totalSkipped,
      folderCount: _selectedIds.length,
    ));
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      key: const ValueKey('curation_batch_add_dialog'),
      title: Text('加入画单（${widget.items.length} 件）'),
      content: SizedBox(
        width: 360,
        child: _loading
            ? const SizedBox(
                height: 120,
                child: Center(child: CircularProgressIndicator()),
              )
            : Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Row(
                    children: [
                      Expanded(
                        child: TextField(
                          key: const ValueKey('curation_batch_new_folder_input'),
                          controller: _newFolderCtrl,
                          decoration: const InputDecoration(
                            hintText: '快速新建画单…',
                            isDense: true,
                          ),
                          onSubmitted: (_) => _quickCreate(),
                        ),
                      ),
                      TextButton(
                        key: const ValueKey('curation_batch_new_folder_btn'),
                        onPressed: _quickCreate,
                        child: const Text('创建'),
                      ),
                    ],
                  ),
                  const SizedBox(height: 8),
                  ConstrainedBox(
                    constraints: const BoxConstraints(maxHeight: 260),
                    child: _folders.isEmpty
                        ? const Padding(
                            padding: EdgeInsets.all(16),
                            child: Text('暂无画单，可直接在上方创建'),
                          )
                        : ListView.builder(
                            shrinkWrap: true,
                            itemCount: _folders.length,
                            itemBuilder: (ctx, idx) {
                              final f = _folders[idx];
                              final checked = _selectedIds.contains(f.id);
                              return CheckboxListTile(
                                key: ValueKey('curation_batch_folder_${f.id}'),
                                dense: true,
                                value: checked,
                                title: Text(f.name),
                                subtitle: Text('${f.itemCount} 件'),
                                onChanged: (v) {
                                  setState(() {
                                    if (v == true) {
                                      _selectedIds.add(f.id);
                                    } else {
                                      _selectedIds.remove(f.id);
                                    }
                                  });
                                },
                              );
                            },
                          ),
                  ),
                ],
              ),
      ),
      actions: [
        TextButton(
          onPressed: _saving ? null : () => Navigator.pop(context),
          child: const Text('取消'),
        ),
        FilledButton(
          key: const ValueKey('curation_batch_confirm_btn'),
          onPressed: _saving ? null : _confirm,
          child: const Text('确定'),
        ),
      ],
    );
  }
}
