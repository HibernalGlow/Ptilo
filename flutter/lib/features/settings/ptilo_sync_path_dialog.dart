part of 'ptilo_sync_settings_pane.dart';

class _PtiloSyncPathDialog extends StatefulWidget {
  const _PtiloSyncPathDialog({
    required this.title,
    required this.label,
    required this.confirmLabel,
    required this.initialPath,
  });

  final String title;
  final String label;
  final String confirmLabel;
  final String initialPath;

  @override
  State<_PtiloSyncPathDialog> createState() => _PtiloSyncPathDialogState();
}

class _PtiloSyncPathDialogState extends State<_PtiloSyncPathDialog> {
  late final TextEditingController _ctrl = TextEditingController(
    text: widget.initialPath,
  );

  @override
  void dispose() {
    _ctrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return VenireDialogShell(
      icon: Icons.folder_open_rounded,
      title: widget.title,
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: Text(t.ptilo.cancel),
        ),
        FilledButton(
          key: const ValueKey('ptilo_sync_path_dialog_confirm'),
          onPressed: () => Navigator.of(context).pop(_ctrl.text.trim()),
          child: Text(widget.confirmLabel),
        ),
      ],
      child: TextField(
        key: const ValueKey('ptilo_sync_path_dialog_input'),
        controller: _ctrl,
        decoration: InputDecoration(labelText: widget.label),
      ),
    );
  }
}
