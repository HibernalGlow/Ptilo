part of 'ptilo_detail_translation_scope.dart';

// Reuse the application's resolved locale instead of installing a second
// TranslationProvider or changing the app's locale from the feature.
Translations$ptilo$zh_CN _strings(BuildContext context) =>
    (ptiloSettingTranslations(context).$meta.locale == app.AppLocale.enUs
            ? DetailTranslationLocale.enUs.translations
            : DetailTranslationLocale.zhCn.translations)
        .ptilo;

Translations$ptilo$zh_CN ptiloContentStrings(BuildContext context) =>
    _strings(context);

class PtiloDetailTranslateAction extends StatelessWidget {
  const PtiloDetailTranslateAction({
    super.key,
    this.height,
    this.size = ConnectedButtonSize.s,
    this.compactIconOnly = false,
  });

  final double? height;
  final ConnectedButtonSize size;
  final bool compactIconOnly;

  List<VenireMoreMenuItem> _engineItems(
    _TranslationView view,
    Translations$ptilo$zh_CN strings,
  ) => [
    VenireMoreMenuItem(
      label: strings.automatic,
      subtitle: strings.automaticHint,
      checked: view.automatic,
      onPressed: view.controller._toggleAutomatic,
    ),
    VenireMoreMenuItem(
      label: strings.settings,
      icon: Icons.settings_outlined,
      onPressed: view.controller._openSettings,
    ),
    for (final engine in _Engine.available)
      if (engine == _Engine.indexTranslate)
        VenireMoreMenuItem(
          label: strings.indexTranslate,
          checked: view.choice.engine == engine,
          subtitle: view.choice.engine == engine ? view.choice.model.id : null,
          subItems: [
            for (final model in IndexTranslationModel.values)
              VenireMoreMenuItem(
                label: model.id,
                checked: view.choice == (engine: engine, model: model),
                onPressed: view.busy
                    ? null
                    : () => view.controller._choose(engine, model: model),
              ),
          ],
        )
      else
        VenireMoreMenuItem(
          label: engine.label(strings),
          checked: view.choice.engine == engine,
          onPressed: view.busy ? null : () => view.controller._choose(engine),
        ),
    if (view.showTranslated && view.failed && !view.busy)
      VenireMoreMenuItem(
        label: strings.original,
        onPressed: view.controller._showOriginal,
      ),
  ];

  @override
  Widget build(BuildContext context) {
    final view = context.dependOnInheritedWidgetOfExactType<_TranslationView>();
    if (view == null || !view.enabled) return const SizedBox.shrink();
    final strings = _strings(context);
    final tooltip = view.mode == PtiloTranslationDisplay.originalOnly
        ? strings.settings
        : view.busy
        ? strings.translating
        : view.failed
        ? strings.retry
        : view.showTranslated
        ? strings.original
        : strings.translate;
    if (compactIconOnly) {
      final scheme = Theme.of(context).colorScheme;
      final active = view.showTranslated && !view.failed;
      final fg = active
          ? scheme.onPrimaryContainer
          : view.failed
          ? scheme.error
          : scheme.onSurfaceVariant;
      final bg = active ? scheme.primaryContainer : Colors.transparent;
      return Builder(
        builder: (btnContext) {
          void openEngineMenu() {
            final box = btnContext.findRenderObject() as RenderBox?;
            if (box == null || !box.hasSize) return;
            final navBox =
                Navigator.of(btnContext).context.findRenderObject()
                    as RenderBox?;
            final topLeft = box.localToGlobal(Offset.zero, ancestor: navBox);
            showVenireAnchoredMenu(
              context: btnContext,
              anchorOf: () => topLeft & box.size,
              placement: PopupPlacement.overAnchorEnd,
              items: _engineItems(view, strings),
            );
          }

          return Tooltip(
            message: '$tooltip（长按切换引擎）',
            child: GestureDetector(
              behavior: HitTestBehavior.translucent,
              onSecondaryTap: openEngineMenu,
              child: Material(
                key: const ValueKey('ptilo_detail_translate'),
                color: bg,
                shape: RoundedSuperellipseBorder(
                  borderRadius: BorderRadius.circular(10),
                ),
                clipBehavior: Clip.antiAlias,
                child: InkWell(
                  onTap: view.busy ? null : view.controller._toggle,
                  onLongPress: openEngineMenu,
                  child: SizedBox.square(
                    dimension: 32,
                    child: Center(
                      child: view.busy
                          ? const SizedBox.square(
                              dimension: 15,
                              child: LoadingIndicatorM3E(),
                            )
                          : VenireAutoGlyphIcon.fromIconData(
                              view.failed
                                  ? Icons.refresh_rounded
                                  : Icons.translate_rounded,
                              size: 18,
                              color: fg,
                            ),
                    ),
                  ),
                ),
              ),
            ),
          );
        },
      );
    }
    return ConnectedButtonGroup(
      size: size,
      height: height,
      items: [
        ConnectedButtonItem(
          key: const ValueKey('ptilo_detail_translate'),
          tooltip: tooltip,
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
          icon: const GlyphIcon(AppGlyphs.chevronDown),
          menuItemsBuilder: (_) => _engineItems(view, strings),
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

  String? _error;

  void _submit() {
    final endpoint = _url.text.trim();
    final model = _model.text.trim();
    final uri = Uri.tryParse(endpoint);
    if (uri == null ||
        !uri.hasAuthority ||
        !const {'http', 'https'}.contains(uri.scheme) ||
        uri.userInfo.isNotEmpty ||
        uri.hasQuery ||
        uri.hasFragment ||
        model.isEmpty) {
      setState(() => _error = widget.strings.invalidLocal);
      return;
    }
    Navigator.of(context).pop((url: endpoint, model: model));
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
        FilledButton(onPressed: _submit, child: Text(t.apply)),
      ],
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(t.localHint),
          if (_error case final error?)
            Text(
              error,
              style: TextStyle(color: Theme.of(context).colorScheme.error),
            ),
          const SizedBox(height: 10),
          TextField(
            controller: _url,
            keyboardType: TextInputType.url,
            decoration: InputDecoration(labelText: t.endpoint),
          ),
          const SizedBox(height: 10),
          TextField(
            controller: _model,
            decoration: InputDecoration(labelText: t.model),
          ),
        ],
      ),
    );
  }
}
