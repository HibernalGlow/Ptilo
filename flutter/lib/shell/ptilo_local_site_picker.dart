import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import '../workspace/ptilo_external_engine_resolver.dart';
import '../workspace/ptilo_workspace_controller.dart';
import 'ptilo_active_site_scope.dart';
import 'ptilo_site_archetype.dart';
import 'ptilo_site_strings.dart';

const ptiloCombinedSite = 'all_prisma';

String ptiloSiteLabel(PtiloWorkspaceController controller, String sourceId) {
  final id = ptiloCanonicalSiteKey(sourceId);
  if (id == 'pixiv') return 'Pixiv';
  return controller.sourceRegistry.byId(id)?.descriptor.displayName ??
      controller.sourceCapabilities.displayNameOf(id);
}

/// Inject the selected site only below this builder. A new parent site starts
/// a fresh local selection, while ordinary workspace rebuilds keep it intact.
class PtiloLocalSitePicker extends StatefulWidget {
  const PtiloLocalSitePicker({
    super.key,
    required this.controller,
    required this.builder,
    this.initialSite,
    this.menuKey,
    this.extraSites = const [],
  });

  final PtiloWorkspaceController controller;
  final String? initialSite;
  final Key? menuKey;
  final Iterable<String> extraSites;
  final Widget Function(BuildContext, PtiloActiveSiteContext, Widget) builder;

  @override
  State<PtiloLocalSitePicker> createState() => _PtiloLocalSitePickerState();
}

class _PtiloLocalSitePickerState extends State<PtiloLocalSitePicker> {
  String? _override;
  String? _parent;

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    final inherited = PtiloActiveSiteScope.maybeOf(context);
    final parent = ptiloCanonicalSiteKey(
      widget.initialSite ??
          (inherited == null
              ? c.activeSearchSourceId
              : inherited.isMultiSource
              ? ptiloCombinedSite
              : inherited.sourceId),
    );
    if (_parent != parent) {
      _parent = parent;
      _override = null;
    }
    final id = _override ?? parent;
    final combined = id == ptiloCombinedSite;
    final creds = c.sourceRegistry.credentialsFor(id);
    final descriptor = c.sourceRegistry.byId(id)?.descriptor;
    final site = PtiloActiveSiteContext(
      workspaceId: inherited?.workspaceId ?? 'ptilo',
      sourceId: id,
      engine: ptiloResolveRustEngineForSource(id) ?? id,
      displayName: combined
          ? siteStrings(context).combinedSite
          : ptiloSiteLabel(c, id),
      isMultiSource: combined,
      archetype: resolvePtiloSiteArchetypeForInstance(id),
      baseUrl: combined
          ? ''
          : creds.customBaseUrl.isNotEmpty
          ? creds.customBaseUrl
          : descriptor?.baseUrl ??
                (id == 'pixiv' ? 'https://www.pixiv.net' : ''),
      hasCredentials: id == 'pixiv'
          ? c.resolvedActiveAccountProfile.authenticated
          : !combined && creds.hasCredentials,
      accentColor: descriptor == null || combined
          ? null
          : Color(descriptor.accentColorHex),
    );
    return PtiloActiveSiteScope(
      site: site,
      child: Builder(
        builder: (context) => widget.builder(
          context,
          site,
          PtiloSiteMenu(
            key: widget.menuKey,
            controller: c,
            value: id,
            includeCombined: true,
            extraSites: widget.extraSites,
            onChanged: (value) => setState(() => _override = value),
          ),
        ),
      ),
    );
  }
}

/// Controlled mode is also used by forms that require a concrete source.
class PtiloSiteMenu extends StatelessWidget {
  const PtiloSiteMenu({
    super.key,
    required this.controller,
    required this.value,
    required this.onChanged,
    this.includeCombined = false,
    this.allowedSites,
    this.extraSites = const [],
  });

  final PtiloWorkspaceController controller;
  final String value;
  final ValueChanged<String> onChanged;
  final bool includeCombined;
  final Iterable<String>? allowedSites;
  final Iterable<String> extraSites;

  @override
  Widget build(BuildContext context) {
    final s = siteStrings(context);
    final selected = ptiloCanonicalSiteKey(value);
    final ids = <String>{
      if (includeCombined) ptiloCombinedSite,
      'pixiv',
      for (final src in controller.enabledExternalSources)
        if (ptiloResolveRustEngineForSource(src.descriptor.id) != null)
          ptiloCanonicalSiteKey(src.descriptor.id),
      ...extraSites.map(ptiloCanonicalSiteKey),
      selected,
    };
    if (!includeCombined) ids.remove(ptiloCombinedSite);
    if (allowedSites != null) {
      final allowed = allowedSites!.map(ptiloCanonicalSiteKey).toSet();
      ids.retainWhere((id) => id == ptiloCombinedSite || allowed.contains(id));
      ids.addAll(allowed);
    }
    String label(String id) => id == ptiloCombinedSite
        ? s.combinedSite
        : ptiloSiteLabel(controller, id);
    final scheme = Theme.of(context).colorScheme;
    return VenireMoreMenuButton(
      tooltip: s.chooseSite,
      placement: PopupPlacement.overAnchorStart,
      itemsBuilder: (_) => [
        for (final id in ids)
          VenireMoreMenuItem(
            key: ValueKey('ptilo_local_site_$id'),
            icon: id == ptiloCombinedSite
                ? Icons.hub_outlined
                : Icons.public_rounded,
            checked: selected == id,
            label: label(id),
            onPressed: () => onChanged(id),
          ),
      ],
      child: Material(
        color: scheme.secondaryContainer,
        shape: const StadiumBorder(),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(
                selected == ptiloCombinedSite
                    ? Icons.hub_outlined
                    : Icons.public_rounded,
                size: 16,
                color: scheme.onSecondaryContainer,
              ),
              const SizedBox(width: 6),
              Flexible(
                child: Text(
                  label(selected),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelLarge
                      ?.copyWith(color: scheme.onSecondaryContainer),
                ),
              ),
              GlyphIcon(
                AppGlyphs.chevronDown,
                size: 16,
                color: scheme.onSecondaryContainer,
              ),
            ],
          ),
        ),
      ),
    );
  }
}
