import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import '../../shell/ptilo_local_site_picker.dart';
import '../../shell/ptilo_site_strings.dart';
import '../../workspace/ptilo_external_engine_resolver.dart';
import '../../workspace/ptilo_workspace_controller.dart';

/// The text remains a single site-native query. Keep quoted phrases intact,
/// including commas and spaces within quotes.
List<String> presetTerms(String text) =>
    RegExp(r'(?:[^\s,，"]+|"[^"]*"?)+')
        .allMatches(text)
        .map((match) => match[0]!)
        .toList();

String _formatTagForQuery(String raw) {
  final trimmed = raw.trim();
  if (trimmed.contains(RegExp(r'[\s,，]')) &&
      !(trimmed.startsWith('"') && trimmed.endsWith('"'))) {
    return '"$trimmed"';
  }
  return trimmed;
}

class _ExpressiveFieldBox extends StatefulWidget {
  const _ExpressiveFieldBox({
    required this.label,
    required this.leadingIcon,
    required this.child,
    this.trailing,
    this.helperText,
    this.onClear,
  });

  final String label;
  final IconData leadingIcon;
  final Widget child;
  final Widget? trailing;
  final String? helperText;
  final VoidCallback? onClear;

  @override
  State<_ExpressiveFieldBox> createState() => _ExpressiveFieldBoxState();
}

class _ExpressiveFieldBoxState extends State<_ExpressiveFieldBox> {
  bool _focused = false;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final s = siteStrings(context);
    final labelColor = _focused ? colors.primary : colors.onSurfaceVariant;
    final borderColor = _focused
        ? colors.primary.withValues(alpha: 0.65)
        : colors.outlineVariant.withValues(alpha: 0.45);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      mainAxisSize: MainAxisSize.min,
      children: [
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 4),
          child: Row(
            children: [
              Expanded(
                child: Text(
                  widget.label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: theme.textTheme.labelSmall?.copyWith(
                    color: labelColor,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
              if (widget.trailing != null) widget.trailing!,
            ],
          ),
        ),
        const SizedBox(height: 6),
        Focus(
          canRequestFocus: false,
          skipTraversal: true,
          onFocusChange: (focused) {
            if (_focused != focused) setState(() => _focused = focused);
          },
          child: AnimatedContainer(
            duration: VenireMotion.fastEffects,
            decoration: ShapeDecoration(
              color: colors.surfaceContainerHigh,
              shape: RoundedSuperellipseBorder(
                borderRadius: BorderRadius.circular(VenireShapes.large),
                side: BorderSide(
                  color: borderColor,
                  width: _focused ? 1.4 : 1.0,
                ),
              ),
            ),
            padding: const EdgeInsets.fromLTRB(14, 10, 6, 10),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.center,
              children: [
                Icon(widget.leadingIcon, size: 19, color: labelColor),
                const SizedBox(width: 10),
                Expanded(
                  child: Theme(
                    data: theme.copyWith(
                      inputDecorationTheme: const InputDecorationTheme(
                        filled: false,
                        border: InputBorder.none,
                        enabledBorder: InputBorder.none,
                        focusedBorder: InputBorder.none,
                        disabledBorder: InputBorder.none,
                        isDense: true,
                        contentPadding: EdgeInsets.zero,
                      ),
                    ),
                    child: widget.child,
                  ),
                ),
                if (widget.onClear != null)
                  IconButton(
                    tooltip: s.presetClear,
                    visualDensity: VisualDensity.compact,
                    padding: EdgeInsets.zero,
                    constraints: const BoxConstraints.tightFor(
                      width: 36,
                      height: 36,
                    ),
                    onPressed: widget.onClear,
                    icon: GlyphIcon(
                      AppGlyphs.close,
                      size: 16,
                      color: colors.onSurfaceVariant,
                    ),
                  )
                else
                  const SizedBox(width: 8),
              ],
            ),
          ),
        ),
        if (widget.helperText != null && widget.helperText!.isNotEmpty) ...[
          const SizedBox(height: 5),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 6),
            child: Text(
              widget.helperText!,
              maxLines: 2,
              overflow: TextOverflow.ellipsis,
              style: theme.textTheme.bodySmall?.copyWith(
                color: colors.onSurfaceVariant.withValues(alpha: 0.85),
              ),
            ),
          ),
        ],
      ],
    );
  }
}

class PresetNameField extends StatelessWidget {
  const PresetNameField({
    super.key,
    required this.controller,
    required this.onChanged,
  });

  final TextEditingController controller;
  final VoidCallback onChanged;

  @override
  Widget build(BuildContext context) {
    final s = siteStrings(context);
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    return _ExpressiveFieldBox(
      label: s.presetName,
      leadingIcon: Icons.edit_outlined,
      onClear: controller.text.isEmpty
          ? null
          : () {
              controller.clear();
              onChanged();
            },
      child: TextField(
        key: const ValueKey('preset_edit_name'),
        controller: controller,
        onChanged: (_) => onChanged(),
        textInputAction: TextInputAction.next,
        style: theme.textTheme.titleMedium?.copyWith(
          fontWeight: FontWeight.w700,
          color: colors.onSurface,
        ),
        decoration: InputDecoration.collapsed(
          hintText: s.presetName,
          hintStyle: theme.textTheme.titleMedium?.copyWith(
            color: colors.onSurfaceVariant.withValues(alpha: 0.5),
            fontWeight: FontWeight.w500,
          ),
        ),
      ),
    );
  }
}

class PresetTagField extends StatelessWidget {
  const PresetTagField({
    super.key,
    required this.controller,
    required this.onChanged,
    this.quickTags = const [],
  });

  final TextEditingController controller;
  final VoidCallback onChanged;
  final List<String> quickTags;

  @override
  Widget build(BuildContext context) {
    final s = siteStrings(context);
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final tags = presetTerms(controller.text);
    final existingLower = {
      for (final tag in tags) tag.replaceAll('"', '').trim().toLowerCase(),
    };
    final suggestions = [
      for (final raw in quickTags)
        if (raw.trim().isNotEmpty &&
            !existingLower.contains(raw.trim().toLowerCase()))
          raw.trim(),
    ].take(10).toList(growable: false);

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      mainAxisSize: MainAxisSize.min,
      spacing: 8,
      children: [
        _ExpressiveFieldBox(
          label: s.presetTags,
          leadingIcon: Icons.tag_rounded,
          helperText: s.presetTagsHelp,
          trailing: tags.isEmpty
              ? null
              : DecoratedBox(
                  decoration: ShapeDecoration(
                    color: colors.primaryContainer,
                    shape: const StadiumBorder(),
                  ),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 8,
                      vertical: 2,
                    ),
                    child: Text(
                      s.presetTagCount(count: tags.length),
                      style: theme.textTheme.labelSmall?.copyWith(
                        color: colors.onPrimaryContainer,
                        fontWeight: FontWeight.w700,
                        fontFeatures: const [FontFeature.tabularFigures()],
                      ),
                    ),
                  ),
                ),
          onClear: controller.text.isEmpty
              ? null
              : () {
                  controller.clear();
                  onChanged();
                },
          child: TextField(
            key: const ValueKey('preset_edit_query'),
            controller: controller,
            onChanged: (_) => onChanged(),
            minLines: 1,
            maxLines: 3,
            style: theme.textTheme.bodyMedium?.copyWith(
              color: colors.onSurface,
              fontWeight: FontWeight.w500,
            ),
            decoration: InputDecoration.collapsed(
              hintText: s.presetTagsHelp,
              hintStyle: theme.textTheme.bodyMedium?.copyWith(
                color: colors.onSurfaceVariant.withValues(alpha: 0.5),
              ),
            ),
          ),
        ),
        if (tags.isNotEmpty)
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              for (var i = 0; i < tags.length; i++)
                Material(
                  color: colors.secondaryContainer,
                  shape: VenireShapes.allShape(VenireShapes.medium),
                  clipBehavior: Clip.antiAlias,
                  child: InkWell(
                    key: ValueKey('preset_tag_$i'),
                    onTap: () {
                      final next = [...tags]..removeAt(i);
                      controller.text = next.join(' ');
                      onChanged();
                    },
                    child: Padding(
                      padding: const EdgeInsets.fromLTRB(10, 6, 8, 6),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        spacing: 4,
                        children: [
                          Flexible(
                            child: Text(
                              '#${tags[i]}',
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: theme.textTheme.labelMedium?.copyWith(
                                color: colors.onSecondaryContainer,
                                fontWeight: FontWeight.w600,
                              ),
                            ),
                          ),
                          GlyphIcon(
                            AppGlyphs.close,
                            size: 13,
                            color: colors.onSecondaryContainer.withValues(
                              alpha: 0.8,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
            ],
          ),
        if (suggestions.isNotEmpty) ...[
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 4),
            child: Text(
              s.presetQuickTags,
              style: theme.textTheme.labelSmall?.copyWith(
                color: colors.onSurfaceVariant,
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: Row(
              spacing: 6,
              children: [
                for (final tag in suggestions)
                  VenireSelectablePill(
                    key: ValueKey('preset_quick_tag_$tag'),
                    selected: false,
                    icon: Icons.add_rounded,
                    label: tag.replaceFirst(RegExp(r'^#+'), ''),
                    minHeight: 32,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 5,
                    ),
                    onTap: () {
                      final current = controller.text.trim();
                      final token = _formatTagForQuery(tag);
                      controller.text = current.isEmpty
                          ? token
                          : '$current $token';
                      onChanged();
                    },
                  ),
              ],
            ),
          ),
        ],
      ],
    );
  }
}

class PresetSitesField extends StatelessWidget {
  const PresetSitesField({
    super.key,
    required this.controller,
    required this.primary,
    required this.extra,
    required this.editing,
    required this.onPrimary,
    required this.onExtra,
  });

  final PtiloWorkspaceController controller;
  final String primary;
  final List<String> extra;
  final bool editing;
  final ValueChanged<String> onPrimary;
  final ValueChanged<List<String>> onExtra;

  @override
  Widget build(BuildContext context) {
    final s = siteStrings(context);
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final available = <String>{
      'pixiv',
      for (final src in controller.enabledExternalSources)
        if (ptiloResolveRustEngineForSource(src.descriptor.id) != null)
          ptiloCanonicalSiteKey(src.descriptor.id),
      ...controller.searchPresets
          .expand((p) => p.providerIds)
          .map(ptiloCanonicalSiteKey),
      ptiloCanonicalSiteKey(primary),
      ...extra.map(ptiloCanonicalSiteKey),
    }..remove(ptiloCombinedSite);
    final others = available.where((id) => id != primary).toList();
    final selectedOthers = others.where(extra.contains).toList();
    final unselectedOthers = others
        .where((id) => !extra.contains(id))
        .toList();
    return Material(
      shape: VenireShapes.allShape(VenireShapes.large),
      color: colors.surfaceContainerHigh,
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          mainAxisSize: MainAxisSize.min,
          children: [
            Row(
              spacing: 10,
              children: [
                VenireTonalIconBadge(
                  active: true,
                  child: Icon(
                    Icons.public_rounded,
                    size: 17,
                    color: VenireTonalIconBadge.foregroundColorOf(
                      context,
                      active: true,
                    ),
                  ),
                ),
                Expanded(
                  child: Text(
                    s.presetPrimary,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: theme.textTheme.titleSmall?.copyWith(
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
                Flexible(
                  flex: 2,
                  child: PtiloSiteMenu(
                    key: ValueKey(
                      editing ? 'preset_edit_site' : 'preset_save_site',
                    ),
                    controller: controller,
                    value: primary,
                    extraSites: available,
                    onChanged: onPrimary,
                  ),
                ),
              ],
            ),
            if (others.isNotEmpty) ...[
              const SizedBox(height: 10),
              Divider(
                height: 1,
                color: colors.outlineVariant.withValues(alpha: 0.35),
              ),
              const SizedBox(height: 10),
              Text(
                s.presetExtraSites,
                style: theme.textTheme.labelSmall?.copyWith(
                  color: colors.onSurfaceVariant,
                  fontWeight: FontWeight.w600,
                ),
              ),
              const SizedBox(height: 2),
              Text(
                s.presetExtraSitesHint,
                style: theme.textTheme.bodySmall?.copyWith(
                  color: colors.onSurfaceVariant.withValues(alpha: 0.85),
                ),
              ),
              const SizedBox(height: 8),
              if (selectedOthers.isNotEmpty) ...[
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    for (final site in selectedOthers)
                      VenireSelectablePill(
                        key: ValueKey('preset_extra_$site'),
                        selected: true,
                        icon: Icons.check_rounded,
                        label: ptiloSiteLabel(controller, site),
                        minHeight: 34,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 6,
                        ),
                        trailing: GlyphIcon(
                          AppGlyphs.close,
                          size: 14,
                          color: colors.onPrimaryContainer,
                        ),
                        onTap: () => onExtra([...extra]..remove(site)),
                      ),
                  ],
                ),
                if (unselectedOthers.isNotEmpty) const SizedBox(height: 6),
              ],
              if (unselectedOthers.isNotEmpty)
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  child: Row(
                    spacing: 6,
                    children: [
                      for (final site in unselectedOthers)
                        VenireSelectablePill(
                          key: ValueKey('preset_include_$site'),
                          selected: false,
                          icon: Icons.add_rounded,
                          label: ptiloSiteLabel(controller, site),
                          minHeight: 32,
                          padding: const EdgeInsets.symmetric(
                            horizontal: 10,
                            vertical: 5,
                          ),
                          onTap: () => onExtra([...extra, site]),
                        ),
                    ],
                  ),
                ),
            ],
          ],
        ),
      ),
    );
  }
}
