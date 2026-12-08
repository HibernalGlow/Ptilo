part of 'ptilo_detail_translation_scope.dart';

// Reuse the application's resolved locale instead of installing a second
// TranslationProvider or changing the app's locale from the feature.
Translations$ptilo$zh_CN _strings(BuildContext context) =>
    (ptiloSettingTranslations(context).$meta.locale == app.AppLocale.enUs
            ? DetailTranslationLocale.enUs.translations
            : DetailTranslationLocale.zhCn.translations)
        .ptilo;

class PtiloDetailTranslateAction extends StatelessWidget {
  const PtiloDetailTranslateAction({super.key});

  @override
  Widget build(BuildContext context) {
    final view = context.dependOnInheritedWidgetOfExactType<_TranslationView>();
    if (view == null || !view.enabled) return const SizedBox.shrink();
    final strings = _strings(context);
    // The retained inspector can be docked at a width narrower than both
    // icon targets together. Keep both actions reachable in that layout.
    return Wrap(
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        M3EIconButton(
          variant: M3EIconButtonVariant.tonal,
          key: const ValueKey('ptilo_detail_translate'),
          tooltip: view.busy
              ? strings.translating
              : view.showTranslated
              ? strings.original
              : view.failed
              ? strings.retry
              : strings.translate,
          isSelected: view.showTranslated,
          selectedIcon: const Icon(Icons.translate_rounded),
          icon: view.busy
              ? const SizedBox.square(
                  dimension: 18,
                  child: CircularProgressIndicator(strokeWidth: 2),
                )
              : Icon(
                  view.failed ? Icons.refresh_rounded : Icons.translate_rounded,
                ),
          onPressed: view.busy ? null : view.controller._toggle,
        ),
        PopupMenuButton<_Engine>(
          key: const ValueKey('ptilo_detail_translation_engine'),
          tooltip: strings.engine,
          enabled: !view.busy,
          icon: const Icon(Icons.expand_more_rounded),
          onSelected: view.controller._choose,
          itemBuilder: (context) => [
            CheckedPopupMenuItem(
              value: _Engine.google,
              checked: view.engine == _Engine.google,
              child: Text(strings.google),
            ),
            if (AppleSystemTranslator.isHostSupported)
              CheckedPopupMenuItem(
                value: _Engine.apple,
                checked: view.engine == _Engine.apple,
                child: Text(strings.apple),
              ),
            CheckedPopupMenuItem(
              value: _Engine.local,
              checked: view.engine == _Engine.local,
              child: Text(strings.local),
            ),
          ],
        ),
      ],
    );
  }
}

class _LocalModelDialog extends StatefulWidget {
  const _LocalModelDialog({required this.initial, required this.strings});

  final PtiloLocalTranslationConfig initial;
  final Translations$ptilo$zh_CN strings;

  @override
  State<_LocalModelDialog> createState() => _LocalModelDialogState();
}

class _LocalModelDialogState extends State<_LocalModelDialog> {
  late final _url = TextEditingController(text: widget.initial.url);
  late final _model = TextEditingController(text: widget.initial.model);

  @override
  void dispose() {
    _url.dispose();
    _model.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final t = widget.strings;
    return AlertDialog(
      title: Text(t.configureLocal),
      scrollable: true,
      content: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(t.localHint),
          TextField(
            controller: _url,
            keyboardType: TextInputType.url,
            decoration: InputDecoration(labelText: t.endpoint),
          ),
          TextField(
            controller: _model,
            decoration: InputDecoration(labelText: t.model),
          ),
        ],
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: Text(t.cancel),
        ),
        FilledButton(
          onPressed: () =>
              Navigator.of(context)
                  .pop((url: _url.text.trim(), model: _model.text.trim())),
          child: Text(t.apply),
        ),
      ],
    );
  }
}
