part of 'ptilo_detail_translation_scope.dart';

// Reuse the application's resolved locale instead of installing a second
// TranslationProvider or changing the app's locale from the feature.
Translations$ptilo$zh_CN _strings(BuildContext context) =>
    (ptiloSettingTranslations(context).$meta.locale == app.AppLocale.enUs
            ? DetailTranslationLocale.enUs.translations
            : DetailTranslationLocale.zhCn.translations)
        .ptilo;

class PtiloDetailTranslateAction extends StatelessWidget {
  const PtiloDetailTranslateAction({super.key, this.height});

  final double? height;

  @override
  Widget build(BuildContext context) {
    final view = context.dependOnInheritedWidgetOfExactType<_TranslationView>();
    if (view == null || !view.enabled) return const SizedBox.shrink();
    final strings = _strings(context);
    return ConnectedButtonGroup(
      size: ConnectedButtonSize.s,
      height: height,
      items: [
        ConnectedButtonItem(
          key: const ValueKey('ptilo_detail_translate'),
          tooltip: view.busy
              ? strings.translating
              : view.showTranslated
              ? strings.original
              : view.failed
              ? strings.retry
              : strings.translate,
          selected: view.showTranslated,
          enabled: !view.busy,
          icon: view.busy
              ? const SizedBox.square(
                  dimension: 16,
                  child: LoadingIndicatorM3E(),
                )
              : VenireAutoGlyphIcon.fromIconData(
                  view.failed ? Icons.refresh_rounded : Icons.translate_rounded,
                ),
          onPressed: view.busy ? null : view.controller._toggle,
        ),
        ConnectedButtonItem(
          key: const ValueKey('ptilo_detail_translation_engine'),
          tooltip: strings.engine,
          enabled: !view.busy,
          icon: const GlyphIcon(AppGlyphs.chevronDown),
          menuItemsBuilder: (_) => [
            VenireMoreMenuItem(
              label: strings.google,
              checked: view.engine == _Engine.google,
              onPressed: () => view.controller._choose(_Engine.google),
            ),
            for (final (engine, label) in [
              (_Engine.indexTranslate, strings.indexTranslate),
              (_Engine.baidu, strings.baidu),
              (_Engine.microsoft, strings.microsoft),
            ])
              VenireMoreMenuItem(
                label: label,
                checked: view.engine == engine,
                onPressed: () => view.controller._choose(engine),
              ),
            if (AppleSystemTranslator.isHostSupported)
              VenireMoreMenuItem(
                label: strings.apple,
                checked: view.engine == _Engine.apple,
                onPressed: () => view.controller._choose(_Engine.apple),
              ),
            VenireMoreMenuItem(
              label: strings.local,
              checked: view.engine == _Engine.local,
              onPressed: () => view.controller._choose(_Engine.local),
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
    return VenireDialogShell(
      icon: Icons.translate_rounded,
      title: t.configureLocal,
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
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(t.localHint),
          const SizedBox(height: 10),
          TextField(
            controller: _url,
            keyboardType: TextInputType.url,
            decoration: InputDecoration(
              labelText: t.endpoint,
              border: const OutlineInputBorder(),
            ),
          ),
          const SizedBox(height: 10),
          TextField(
            controller: _model,
            decoration: InputDecoration(
              labelText: t.model,
              border: const OutlineInputBorder(),
            ),
          ),
        ],
      ),
    );
  }
}
