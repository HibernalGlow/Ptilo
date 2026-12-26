import 'dart:io';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 跨站本地画单分组管理视图（纯薄 UI，所有持久化、排序、去重与封面回退均由 Rust 驱动）。
class PtiloCurationFoldersView extends StatefulWidget {
  const PtiloCurationFoldersView({
    super.key,
    required this.client,
    this.onOpenWork,
  });

  final PtiloCoreClient client;
  final void Function(PtiloCurationItem item)? onOpenWork;

  @override
  State<PtiloCurationFoldersView> createState() =>
      _PtiloCurationFoldersViewState();
}

class _PtiloCurationFoldersViewState extends State<PtiloCurationFoldersView> {
  final TextEditingController _searchCtrl = TextEditingController();
  List<PtiloCurationGroup> _groups = const [];
  List<PtiloCurationFolder> _folders = const [];
  String? _selectedGroupKey; // null = 全部, '' = 未分组
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _reload();
  }

  @override
  void dispose() {
    _searchCtrl.dispose();
    super.dispose();
  }

  Future<void> _reload() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final groups = await widget.client.listCurationGroups();
      final folders = await widget.client.listCurationFolders(
        groupKey: _selectedGroupKey,
        query: _searchCtrl.text.trim().isEmpty ? null : _searchCtrl.text.trim(),
      );
      if (!mounted) return;
      setState(() {
        _groups = groups;
        _folders = folders;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = '$e';
        _loading = false;
      });
    }
  }

  Future<void> _createGroup() async {
    final name = await _promptText(
      title: '新建画单分组',
      label: '分组名称',
      confirmLabel: '创建',
      keyPrefix: 'curation_group_dialog',
    );
    if (name == null || name.isEmpty) return;
    await widget.client.upsertCurationGroup(name: name);
    await _reload();
  }

  Future<void> _deleteGroup(PtiloCurationGroup group) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('解散分组'),
        content: Text('确定删除分组「${group.name}」吗？下属画单会保留并移至「未分组」。'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: const Text('取消'),
          ),
          FilledButton(
            key: const ValueKey('curation_confirm_delete_group'),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('解散'),
          ),
        ],
      ),
    );
    if (ok != true) return;
    await widget.client.deleteCurationGroup(group.groupKey);
    if (_selectedGroupKey == group.groupKey) _selectedGroupKey = null;
    await _reload();
  }

  Future<void> _openFolderEditor({PtiloCurationFolder? existing}) async {
    final nameCtrl = TextEditingController(text: existing?.name ?? '');
    final descCtrl = TextEditingController(text: existing?.description ?? '');
    final coverUrlCtrl = TextEditingController(text: existing?.coverUrl ?? '');
    final coverPathCtrl = TextEditingController(
      text: existing?.coverLocalPath ?? '',
    );
    var groupKey = existing?.groupKey ?? (_selectedGroupKey ?? '');
    var isPinned = existing?.isPinned ?? false;
    var clearCover = false;

    final saved = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setDialogState) => AlertDialog(
          key: const ValueKey('curation_folder_editor_dialog'),
          title: Text(existing == null ? '新建画单' : '编辑画单'),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                TextField(
                  key: const ValueKey('curation_folder_name_input'),
                  controller: nameCtrl,
                  decoration: const InputDecoration(labelText: '画单名称'),
                  autofocus: true,
                ),
                const SizedBox(height: 8),
                TextField(
                  controller: descCtrl,
                  decoration: const InputDecoration(labelText: '简介（可选）'),
                  maxLines: 2,
                ),
                const SizedBox(height: 8),
                DropdownButtonFormField<String>(
                  initialValue: _groups.any((g) => g.groupKey == groupKey)
                      ? groupKey
                      : '',
                  decoration: const InputDecoration(labelText: '所属分组'),
                  items: [
                    const DropdownMenuItem(value: '', child: Text('未分组')),
                    for (final g in _groups)
                      DropdownMenuItem(value: g.groupKey, child: Text(g.name)),
                  ],
                  onChanged: (v) => setDialogState(() => groupKey = v ?? ''),
                ),
                SwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  title: const Text('置顶画单'),
                  value: isPinned,
                  onChanged: (v) => setDialogState(() => isPinned = v),
                ),
                const Divider(),
                TextField(
                  key: const ValueKey('curation_folder_cover_url_input'),
                  controller: coverUrlCtrl,
                  enabled: !clearCover,
                  decoration: const InputDecoration(
                    labelText: '自定义封面 URL（留空则回退首图）',
                  ),
                ),
                const SizedBox(height: 8),
                TextField(
                  key: const ValueKey('curation_folder_cover_path_input'),
                  controller: coverPathCtrl,
                  enabled: !clearCover,
                  decoration: const InputDecoration(
                    labelText: '本地封面路径（优先于 URL）',
                  ),
                ),
                if (existing != null)
                  Align(
                    alignment: Alignment.centerRight,
                    child: TextButton.icon(
                      key: const ValueKey('curation_folder_clear_cover_btn'),
                      onPressed: () => setDialogState(() {
                        clearCover = true;
                        coverUrlCtrl.clear();
                        coverPathCtrl.clear();
                      }),
                      icon: const Icon(Icons.layers_clear_outlined, size: 18),
                      label: const Text('清除自定义封面'),
                    ),
                  ),
              ],
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(ctx, false),
              child: const Text('取消'),
            ),
            FilledButton(
              key: const ValueKey('curation_folder_save_btn'),
              onPressed: () {
                if (nameCtrl.text.trim().isEmpty) return;
                Navigator.pop(ctx, true);
              },
              child: const Text('保存'),
            ),
          ],
        ),
      ),
    );
    if (saved != true) return;
    final name = nameCtrl.text.trim();
    if (existing == null) {
      await widget.client.createCurationFolder(
        name: name,
        description: descCtrl.text.trim(),
        groupKey: groupKey,
        isPinned: isPinned,
        coverUrl: coverUrlCtrl.text.trim().isEmpty
            ? null
            : coverUrlCtrl.text.trim(),
        coverLocalPath: coverPathCtrl.text.trim().isEmpty
            ? null
            : coverPathCtrl.text.trim(),
      );
    } else {
      await widget.client.updateCurationFolder(
        id: existing.id,
        name: name,
        description: descCtrl.text.trim(),
        groupKey: groupKey,
        isPinned: isPinned,
        clearCover: clearCover,
        coverUrl: clearCover || coverUrlCtrl.text.trim().isEmpty
            ? null
            : coverUrlCtrl.text.trim(),
        coverLocalPath: clearCover || coverPathCtrl.text.trim().isEmpty
            ? null
            : coverPathCtrl.text.trim(),
      );
    }
    await _reload();
  }

  Future<void> _deleteFolder(PtiloCurationFolder folder) async {
    await widget.client.deleteCurationFolder(folder.id);
    await _reload();
  }

  Future<void> _openFolderDetail(
    PtiloCurationFolder folder,
    BuildContext anchorContext,
  ) async {
    final detail = await widget.client.getCurationFolder(folder.id, limit: 100);
    if (!mounted || !anchorContext.mounted) return;
    final box = anchorContext.findRenderObject() as RenderBox?;
    final overlay =
        Navigator.of(anchorContext).overlay?.context.findRenderObject()
            as RenderBox?;
    final anchorRect = (box != null && box.hasSize)
        ? (box.localToGlobal(Offset.zero, ancestor: overlay) & box.size)
        : Rect.zero;
    await showVenireAdaptivePanel<void>(
      context: anchorContext,
      anchorRect: anchorRect,
      desktopMinWidth: 360,
      desktopMaxWidth: 420,
      mobileSheetBuilder: (ctx, builder) => showModalBottomSheet<void>(
        context: ctx,
        isScrollControlled: true,
        builder: builder,
      ),
      builder: (ctx) => _FolderItemsSheet(
        client: widget.client,
        folder: detail.folder,
        initialItems: detail.items,
        allFolders: _folders,
        onOpenWork: widget.onOpenWork,
      ),
    );
    await _reload();
  }

  Future<String?> _promptText({
    required String title,
    required String label,
    required String confirmLabel,
    required String keyPrefix,
  }) async {
    final ctrl = TextEditingController();
    return showDialog<String>(
      context: context,
      builder: (ctx) => AlertDialog(
        key: ValueKey(keyPrefix),
        title: Text(title),
        content: TextField(
          key: ValueKey('${keyPrefix}_input'),
          controller: ctrl,
          autofocus: true,
          decoration: InputDecoration(labelText: label),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx),
            child: const Text('取消'),
          ),
          FilledButton(
            key: ValueKey('${keyPrefix}_confirm'),
            onPressed: () => Navigator.pop(ctx, ctrl.text.trim()),
            child: Text(confirmLabel),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(12, 8, 12, 4),
          child: Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _searchCtrl,
                  decoration: const InputDecoration(
                    hintText: '搜索画单…',
                    prefixIcon: Icon(Icons.search, size: 18),
                    isDense: true,
                    border: OutlineInputBorder(),
                  ),
                  onSubmitted: (_) => _reload(),
                ),
              ),
              const SizedBox(width: 8),
              IconButton(
                key: const ValueKey('curation_add_group_btn'),
                tooltip: '新建分组',
                onPressed: _createGroup,
                icon: const Icon(Icons.create_new_folder_outlined),
              ),
              FilledButton.tonalIcon(
                key: const ValueKey('curation_add_folder_btn'),
                onPressed: () => _openFolderEditor(),
                icon: const Icon(Icons.add, size: 18),
                label: const Text('新建画单'),
              ),
            ],
          ),
        ),
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
          child: Row(
            children: [
              ChoiceChip(
                key: const ValueKey('curation_group_chip_all'),
                label: const Text('全部'),
                selected: _selectedGroupKey == null,
                onSelected: (_) {
                  setState(() => _selectedGroupKey = null);
                  _reload();
                },
              ),
              const SizedBox(width: 6),
              ChoiceChip(
                key: const ValueKey('curation_group_chip_ungrouped'),
                label: const Text('未分组'),
                selected: _selectedGroupKey == '',
                onSelected: (_) {
                  setState(() => _selectedGroupKey = '');
                  _reload();
                },
              ),
              for (final g in _groups) ...[
                const SizedBox(width: 6),
                InputChip(
                  key: ValueKey('curation_group_chip_${g.groupKey}'),
                  label: Text('${g.name} (${g.folderCount})'),
                  selected: _selectedGroupKey == g.groupKey,
                  onSelected: (_) {
                    setState(() => _selectedGroupKey = g.groupKey);
                    _reload();
                  },
                  onDeleted: () => _deleteGroup(g),
                ),
              ],
            ],
          ),
        ),
        if (_error != null)
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 4),
            child: Text(_error!, style: TextStyle(color: cs.error)),
          ),
        Expanded(
          child: _loading
              ? const Center(child: CircularProgressIndicator())
              : _folders.isEmpty
              ? const Center(child: Text('暂无画单，点击右上角「新建画单」开始整理'))
              : GridView.builder(
                  padding: const EdgeInsets.all(12),
                  gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
                    maxCrossAxisExtent: 260,
                    childAspectRatio: 0.92,
                    crossAxisSpacing: 10,
                    mainAxisSpacing: 10,
                  ),
                  itemCount: _folders.length,
                  itemBuilder: (ctx, idx) {
                    final f = _folders[idx];
                    return Builder(
                      builder: (cardCtx) => _FolderCard(
                        folder: f,
                        onTap: () => _openFolderDetail(f, cardCtx),
                        onEdit: () => _openFolderEditor(existing: f),
                        onDelete: () => _deleteFolder(f),
                      ),
                    );
                  },
                ),
        ),
      ],
    );
  }
}

class _FolderCard extends StatelessWidget {
  const _FolderCard({
    required this.folder,
    required this.onTap,
    required this.onEdit,
    required this.onDelete,
  });

  final PtiloCurationFolder folder;
  final VoidCallback onTap;
  final VoidCallback onEdit;
  final VoidCallback onDelete;

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final cover = _buildCover(cs);
    return Card(
      key: ValueKey('curation_folder_card_${folder.id}'),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Expanded(child: cover),
            Padding(
              padding: const EdgeInsets.fromLTRB(10, 8, 4, 8),
              child: Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          folder.name,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.titleSmall,
                        ),
                        Text(
                          '${folder.itemCount} 件作品${folder.isPinned ? ' · 置顶' : ''}',
                          maxLines: 1,
                          style: Theme.of(context).textTheme.bodySmall,
                        ),
                      ],
                    ),
                  ),
                  PopupMenuButton<String>(
                    key: ValueKey('curation_folder_menu_${folder.id}'),
                    onSelected: (v) {
                      if (v == 'edit') onEdit();
                      if (v == 'delete') onDelete();
                    },
                    itemBuilder: (_) => const [
                      PopupMenuItem(value: 'edit', child: Text('编辑 / 封面')),
                      PopupMenuItem(value: 'delete', child: Text('删除画单')),
                    ],
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildCover(ColorScheme cs) {
    final local = folder.coverLocalPath;
    if (local != null && local.isNotEmpty) {
      return Image.file(
        File(local),
        fit: BoxFit.cover,
        errorBuilder: (_, _, _) => _placeholder(cs),
      );
    }
    final url = folder.effectiveCoverUrl;
    if (url != null && url.isNotEmpty) {
      return Image.network(
        url,
        fit: BoxFit.cover,
        errorBuilder: (_, _, _) => _placeholder(cs),
      );
    }
    return _placeholder(cs);
  }

  Widget _placeholder(ColorScheme cs) => ColoredBox(
    color: cs.surfaceContainerHighest,
    child: Center(
      child: Icon(
        Icons.collections_bookmark_outlined,
        size: 36,
        color: cs.onSurfaceVariant,
      ),
    ),
  );
}

class _FolderItemsSheet extends StatefulWidget {
  const _FolderItemsSheet({
    required this.client,
    required this.folder,
    required this.initialItems,
    required this.allFolders,
    this.onOpenWork,
  });

  final PtiloCoreClient client;
  final PtiloCurationFolder folder;
  final List<PtiloCurationItem> initialItems;
  final List<PtiloCurationFolder> allFolders;
  final void Function(PtiloCurationItem item)? onOpenWork;

  @override
  State<_FolderItemsSheet> createState() => _FolderItemsSheetState();
}

class _FolderItemsSheetState extends State<_FolderItemsSheet> {
  late final List<PtiloCurationItem> _items = List.of(widget.initialItems);

  Future<void> _remove(PtiloCurationItem item) async {
    await widget.client.batchRemoveCurationItems(
      folderId: widget.folder.id,
      items: [item],
    );
    if (!mounted) return;
    setState(() => _items.removeWhere((e) => e.compositeKey == item.compositeKey));
  }

  Future<void> _moveTo(PtiloCurationItem item, String targetFolderId) async {
    await widget.client.moveCurationItems(
      fromFolderId: widget.folder.id,
      toFolderId: targetFolderId,
      items: [item],
    );
    if (!mounted) return;
    setState(() => _items.removeWhere((e) => e.compositeKey == item.compositeKey));
  }

  @override
  Widget build(BuildContext context) {
    final targets = widget.allFolders
        .where((f) => f.id != widget.folder.id)
        .toList(growable: false);
    return SafeArea(
      child: SizedBox(
        height: 460,
        child: Column(
          children: [
            ListTile(
              title: Text(widget.folder.name),
              subtitle: Text('${_items.length} 件作品'),
              trailing: IconButton(
                icon: const Icon(Icons.close),
                onPressed: () => Navigator.pop(context),
              ),
            ),
            const Divider(height: 1),
            Expanded(
              child: _items.isEmpty
                  ? const Center(child: Text('画单为空'))
                  : ListView.builder(
                      itemCount: _items.length,
                      itemBuilder: (ctx, idx) {
                        final item = _items[idx];
                        return ListTile(
                          leading: Chip(
                            label: Text(item.sourceId),
                            visualDensity: VisualDensity.compact,
                          ),
                          title: Text(
                            item.title.isEmpty ? item.workId : item.title,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                          ),
                          subtitle: item.authorName.isEmpty
                              ? null
                              : Text(item.authorName),
                          onTap: widget.onOpenWork == null
                              ? null
                              : () => widget.onOpenWork!(item),
                          trailing: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              if (targets.isNotEmpty)
                                PopupMenuButton<String>(
                                  tooltip: '移动到其他画单',
                                  icon: const Icon(Icons.drive_file_move_outline),
                                  onSelected: (fid) => _moveTo(item, fid),
                                  itemBuilder: (_) => [
                                    for (final t in targets)
                                      PopupMenuItem(
                                        value: t.id,
                                        child: Text(t.name),
                                      ),
                                  ],
                                ),
                              IconButton(
                                tooltip: '移出画单',
                                icon: const Icon(Icons.remove_circle_outline),
                                onPressed: () => _remove(item),
                              ),
                            ],
                          ),
                        );
                      },
                    ),
            ),
          ],
        ),
      ),
    );
  }
}
