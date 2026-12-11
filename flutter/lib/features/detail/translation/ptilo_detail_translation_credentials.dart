part of 'ptilo_detail_translation_scope.dart';

extension on _Engine {
  bool get requiresCredentials =>
      this == _Engine.baidu || this == _Engine.microsoft;
}

typedef _CloudCredentials = ({String account, String key});

class _CloudCredentialsDialog extends StatefulWidget {
  const _CloudCredentialsDialog({
    required this.engine,
    required this.strings,
    this.initial,
  });

  final _Engine engine;
  final Translations$ptilo$zh_CN strings;
  final _CloudCredentials? initial;

  @override
  State<_CloudCredentialsDialog> createState() =>
      _CloudCredentialsDialogState();
}

class _CloudCredentialsDialogState extends State<_CloudCredentialsDialog> {
  final _form = GlobalKey<FormState>();
  late final _account = TextEditingController(text: widget.initial?.account);
  late final _key = TextEditingController(text: widget.initial?.key);

  @override
  void dispose() {
    _account.dispose();
    _key.dispose();
    super.dispose();
  }

  String? _required(String? value) => value == null || value.trim().isEmpty
      ? widget.strings.requiredField
      : null;

  void _submit() {
    if (_form.currentState!.validate()) {
      Navigator.of(context)
          .pop((account: _account.text.trim(), key: _key.text.trim()));
    }
  }

  @override
  Widget build(BuildContext context) {
    final t = widget.strings;
    final baidu = widget.engine == _Engine.baidu;
    return VenireDialogShell(
      icon: Icons.translate_rounded,
      title: t.cloudCredentials(engine: baidu ? t.baidu : t.microsoft),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: Text(t.cancel),
        ),
        FilledButton(onPressed: _submit, child: Text(t.apply)),
      ],
      child: Form(
        key: _form,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(t.cloudCredentialsHint),
            const SizedBox(height: 10),
            TextFormField(
              controller: _account,
              autocorrect: false,
              enableSuggestions: false,
              validator: baidu ? _required : null,
              decoration: InputDecoration(
                labelText: baidu ? t.baiduAppId : t.microsoftRegion,
                border: const OutlineInputBorder(),
              ),
            ),
            const SizedBox(height: 10),
            TextFormField(
              controller: _key,
              obscureText: true,
              autocorrect: false,
              enableSuggestions: false,
              validator: _required,
              onFieldSubmitted: (_) => _submit(),
              decoration: InputDecoration(
                labelText: baidu ? t.baiduSecret : t.microsoftKey,
                border: const OutlineInputBorder(),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
