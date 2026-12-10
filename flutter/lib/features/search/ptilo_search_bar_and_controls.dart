import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_search/venire_search.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_smart_router.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_source_scope_sheet.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻原版 `PtiloSearchBar.kt` + `PtiloSearchAutocompleteDropdown.kt`：
/// - 紧凑单行 Pill（46dp / 48dp）专注输入；
/// - 左侧 6 模式切换胶囊（智能 / 关键词 / 插画ID / 画师ID / 小说ID / 网址跳转）；
/// - 悬浮未裁剪联想浮层（`OverlayPortal` + `CompositedTransformFollower`）：
///   顶部直达「搜索 “<词>”」行 + 高亮匹配子串 + 译名 + 点击即搜 / `+` 追加；
/// - 下方智能直达建议胶囊 + 「存为预设」与已选标签 FlowRow。
class PtiloSearchBar extends StatefulWidget {
  const PtiloSearchBar({
    super.key,
    required this.controller,
    required this.queryTextController,
    required this.searchType,
    required this.searchMode,
    required this.isCompact,
    required this.isLoading,
    required this.chips,
    required this.smartSuggestions,
    required this.onSearchTypeChange,
    required this.onDraftChanged,
    required this.onClear,
    required this.onSubmit,
    required this.onRemoveChip,
    required this.onSelectAutocomplete,
    required this.onAppendAutocomplete,
    required this.onSelectSmartSuggestion,
    this.onSavePreset,
    this.showChipTray = true,
    this.trailingAccessory,
    this.leadingTrayChips = const <Widget>[],
  });

  final PtiloWorkspaceController controller;
  final TextEditingController queryTextController;
  final PtiloSearchType searchType;
  final int searchMode;
  final bool isCompact;
  final bool isLoading;
  final List<String> chips;
  final List<PtiloSearchSmartSuggestion> smartSuggestions;
  final ValueChanged<PtiloSearchType> onSearchTypeChange;
  final ValueChanged<String> onDraftChanged;
  final VoidCallback onClear;
  final VoidCallback onSubmit;
  final ValueChanged<String> onRemoveChip;
  final ValueChanged<String> onSelectAutocomplete;
  final ValueChanged<String> onAppendAutocomplete;
  final ValueChanged<PtiloSearchSmartSuggestion> onSelectSmartSuggestion;
  final VoidCallback? onSavePreset;
  final bool showChipTray;
  final Widget? trailingAccessory;

  /// 与「存为预设 / 标签」同排渲染的前置胶囊（如激活筛选摘要），避免单独占行。
  final List<Widget> leadingTrayChips;

  @override
  State<PtiloSearchBar> createState() => _PtiloSearchBarState();
}

class _PtiloSearchBarState extends State<PtiloSearchBar> {
  final OverlayPortalController _overlayController = OverlayPortalController();
  final LayerLink _layerLink = LayerLink();
  final FocusNode _focusNode = FocusNode();
  final GlobalKey _anchorKey = GlobalKey();
  final Object _tapRegionGroupId = Object();

  bool _hasFocus = false;
  double _anchorWidth = 320;
  bool _syncScheduled = false;

  @override
  void initState() {
    super.initState();
    _focusNode.addListener(_handleFocusChange);
    widget.queryTextController.addListener(_handleInputOrControllerChange);
    widget.controller.addListener(_handleInputOrControllerChange);
  }

  @override
  void didUpdateWidget(covariant PtiloSearchBar oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.queryTextController != widget.queryTextController) {
      oldWidget.queryTextController.removeListener(
        _handleInputOrControllerChange,
      );
      widget.queryTextController.addListener(_handleInputOrControllerChange);
    }
    if (oldWidget.controller != widget.controller) {
      oldWidget.controller.removeListener(_handleInputOrControllerChange);
      widget.controller.addListener(_handleInputOrControllerChange);
    }
    _scheduleOverlaySync();
  }

  @override
  void dispose() {
    _focusNode.removeListener(_handleFocusChange);
    widget.queryTextController.removeListener(_handleInputOrControllerChange);
    widget.controller.removeListener(_handleInputOrControllerChange);
    _focusNode.dispose();
    super.dispose();
  }

  void _handleFocusChange() {
    if (_hasFocus == _focusNode.hasFocus) return;
    _hasFocus = _focusNode.hasFocus;
    if (_hasFocus && widget.queryTextController.text.trim().isNotEmpty) {
      widget.controller.fetchAutocomplete(widget.queryTextController.text);
    }
    _scheduleOverlaySync();
    if (mounted) setState(() {});
  }

  void _handleInputOrControllerChange() {
    _scheduleOverlaySync(rebuildIfShowing: true);
  }

  List<PtiloAutocompleteTag> _resolvedTagSuggestions() {
    final structured = widget.controller.autocompleteTagSuggestions;
    if (structured.isNotEmpty) return structured;
    return [
      for (final name in widget.controller.autocompleteSuggestions)
        PtiloAutocompleteTag(name: name),
    ];
  }

  String _currentDraftWord() =>
      PtiloWorkspaceSearchActions.extractAutocompleteLastWord(
        widget.queryTextController.text,
      );

  bool _shouldShowDropdown() {
    if (!_hasFocus) return false;
    final draftWord = _currentDraftWord();
    final suggestions = _resolvedTagSuggestions();
    return draftWord.isNotEmpty || suggestions.isNotEmpty;
  }

  void _scheduleOverlaySync({bool rebuildIfShowing = false}) {
    if (_syncScheduled) return;
    _syncScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _syncScheduled = false;
      if (!mounted) return;
      final box = _anchorKey.currentContext?.findRenderObject() as RenderBox?;
      if (box != null && box.hasSize && box.size.width > 0) {
        _anchorWidth = box.size.width;
      }
      final wantShow = _shouldShowDropdown();
      if (wantShow && !_overlayController.isShowing) {
        _overlayController.show();
      } else if (!wantShow && _overlayController.isShowing) {
        _overlayController.hide();
      } else if (wantShow && rebuildIfShowing && _overlayController.isShowing) {
        setState(() {});
      }
    });
  }

  void _hideOverlayNow() {
    if (_overlayController.isShowing) {
      _overlayController.hide();
    }
  }

  void _dismissDropdown() {
    _focusNode.unfocus();
    widget.controller.clearAutocomplete();
    _hideOverlayNow();
  }

  Widget _buildHighlightedText(
    BuildContext context, {
    required String text,
    required String query,
    required TextStyle? baseStyle,
    required Color highlightColor,
  }) {
    if (query.isEmpty) {
      return Text(
        text,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
        style: baseStyle,
      );
    }
    final lowerText = text.toLowerCase();
    final lowerQuery = query.toLowerCase();
    final idx = lowerText.indexOf(lowerQuery);
    if (idx < 0) {
      return Text(
        text,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
        style: baseStyle,
      );
    }
    final end = idx + query.length;
    return Text.rich(
      TextSpan(
        style: baseStyle,
        children: [
          if (idx > 0) TextSpan(text: text.substring(0, idx)),
          TextSpan(
            text: text.substring(idx, end),
            style: baseStyle?.copyWith(
              color: highlightColor,
              fontWeight: FontWeight.w700,
            ),
          ),
          if (end < text.length) TextSpan(text: text.substring(end)),
        ],
      ),
      maxLines: 1,
      overflow: TextOverflow.ellipsis,
    );
  }

  Widget _buildDropdownOverlay(BuildContext context) {
    if (!_shouldShowDropdown()) {
      return const Positioned(
        left: 0,
        top: 0,
        width: 0,
        height: 0,
        child: SizedBox.shrink(),
      );
    }
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final draftWord = _currentDraftWord();
    final suggestions = _resolvedTagSuggestions()
        .take(8)
        .toList(growable: false);
    final hasExactMatch =
        draftWord.isNotEmpty &&
        suggestions.any(
          (tag) =>
              tag.name.toLowerCase() == draftWord.toLowerCase() ||
              (tag.translatedName?.toLowerCase() == draftWord.toLowerCase()),
        );
    final showDirectRow = draftWord.isNotEmpty && !hasExactMatch;
    final maxViewportW = (MediaQuery.sizeOf(context).width - 24.0).clamp(
      180.0,
      1200.0,
    );
    final dropdownWidth = _anchorWidth.clamp(180.0, maxViewportW);

    return Positioned(
      left: 0,
      top: 0,
      width: dropdownWidth,
      child: CompositedTransformFollower(
        link: _layerLink,
        showWhenUnlinked: false,
        targetAnchor: Alignment.bottomLeft,
        followerAnchor: Alignment.topLeft,
        offset: const Offset(0, 6),
        child: TapRegion(
          groupId: _tapRegionGroupId,
          onTapOutside: (_) => _dismissDropdown(),
          child: Material(
            key: const ValueKey('ptilo_search_autocomplete_dropdown'),
            elevation: 6,
            shadowColor: scheme.shadow.withValues(alpha: 0.22),
            color: scheme.surfaceContainerHigh,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(18),
              side: BorderSide(
                color: scheme.outlineVariant.withValues(alpha: 0.4),
              ),
            ),
            clipBehavior: Clip.antiAlias,
            child: ConstrainedBox(
              constraints: BoxConstraints(
                maxHeight: widget.isCompact ? 240 : 280,
              ),
              child: ListView(
                shrinkWrap: true,
                padding: const EdgeInsets.symmetric(vertical: 4),
                children: [
                  if (showDirectRow) ...[
                    InkWell(
                      key: const ValueKey('ptilo_search_direct_query_row'),
                      onTap: () {
                        _hideOverlayNow();
                        _focusNode.unfocus();
                        widget.controller.clearAutocomplete();
                        widget.onSubmit();
                      },
                      child: Padding(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 14,
                          vertical: 10,
                        ),
                        child: Row(
                          children: [
                            Icon(
                              Icons.search_rounded,
                              size: 18,
                              color: scheme.primary,
                            ),
                            const SizedBox(width: 10),
                            Expanded(
                              child: Text(
                                '搜索 “$draftWord”',
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: textTheme.bodyMedium?.copyWith(
                                  fontWeight: FontWeight.w700,
                                  color: scheme.onSurface,
                                ),
                              ),
                            ),
                            Text(
                              '直达',
                              style: textTheme.labelSmall?.copyWith(
                                color: scheme.primary,
                                fontWeight: FontWeight.w600,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                    if (suggestions.isNotEmpty)
                      Divider(
                        height: 1,
                        color: scheme.outlineVariant.withValues(alpha: 0.24),
                      ),
                  ],
                  for (var i = 0; i < suggestions.length; i++) ...[
                    if (i > 0)
                      Divider(
                        height: 1,
                        indent: 40,
                        color: scheme.outlineVariant.withValues(alpha: 0.16),
                      ),
                    Builder(
                      builder: (context) {
                        final tag = suggestions[i];
                        final translated = tag.translatedName;
                        final showTranslated =
                            translated != null &&
                            translated.isNotEmpty &&
                            translated != tag.name;
                        return InkWell(
                          key: ValueKey('ptilo_autocomplete_item_${tag.name}'),
                          onTap: () {
                            _hideOverlayNow();
                            _focusNode.unfocus();
                            widget.onSelectAutocomplete(tag.name);
                          },
                          child: Padding(
                            padding: const EdgeInsets.fromLTRB(14, 7, 6, 7),
                            child: Row(
                              children: [
                                Icon(
                                  Icons.tag_rounded,
                                  size: 16,
                                  color: scheme.primary,
                                ),
                                const SizedBox(width: 10),
                                Expanded(
                                  child: Column(
                                    mainAxisSize: MainAxisSize.min,
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      _buildHighlightedText(
                                        context,
                                        text: tag.name,
                                        query: draftWord,
                                        baseStyle: textTheme.bodyMedium,
                                        highlightColor: scheme.primary,
                                      ),
                                      if (showTranslated)
                                        _buildHighlightedText(
                                          context,
                                          text: '译：$translated',
                                          query: draftWord,
                                          baseStyle: textTheme.bodySmall
                                              ?.copyWith(
                                                color: scheme.onSurfaceVariant,
                                              ),
                                          highlightColor: scheme.primary,
                                        ),
                                    ],
                                  ),
                                ),
                                IconButton(
                                  key: ValueKey(
                                    'ptilo_autocomplete_append_${tag.name}',
                                  ),
                                  tooltip: '追加标签',
                                  visualDensity: VisualDensity.compact,
                                  icon: const Icon(Icons.add_rounded, size: 17),
                                  onPressed: () {
                                    widget.onAppendAutocomplete(tag.name);
                                    _focusNode.requestFocus();
                                  },
                                ),
                              ],
                            ),
                          ),
                        );
                      },
                    ),
                  ],
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final energy = Theme.of(context).extension<VenireEnergyTheme>();
    final textTheme = Theme.of(context).textTheme;
    final hasText =
        widget.queryTextController.text.isNotEmpty ||
        widget.controller.searchQuery.isNotEmpty;
    final visibleChips = widget.searchType.supportsTagChips
        ? widget.chips
        : const <String>[];
    final shouldShowChipTray =
        widget.showChipTray &&
        (visibleChips.isNotEmpty ||
            widget.onSavePreset != null ||
            widget.leadingTrayChips.isNotEmpty);
    final energyHaloActive =
        energy != null &&
        (widget.searchType == PtiloSearchType.smart ||
            widget.isLoading ||
            hasText);

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        OverlayPortal(
          controller: _overlayController,
          overlayChildBuilder: _buildDropdownOverlay,
          child: Row(
            children: [
              Expanded(
                child: TapRegion(
                  groupId: _tapRegionGroupId,
                  child: CompositedTransformTarget(
                    link: _layerLink,
                    child: Container(
                      key: _anchorKey,
                      child: VenireEnergyHaloDecorator(
                        active: energyHaloActive,
                        isLoading: widget.isLoading,
                        child: Material(
                          color: energy != null
                              ? (energy.brightness == Brightness.light
                                    ? Colors.white
                                    : const Color(0xFF121419))
                              : scheme.surfaceContainerHigh,
                          elevation:
                              energy != null &&
                                  energy.brightness == Brightness.light
                              ? 0.5
                              : 1,
                          shadowColor:
                              energy != null &&
                                  energy.brightness == Brightness.light
                              ? const Color(0x14000000)
                              : Colors.transparent,
                          shape: StadiumBorder(
                            side: energy != null
                                ? BorderSide(
                                    color: energy.brightness == Brightness.light
                                        ? const Color(0x14000000)
                                        : const Color(0x1FFFFFFF),
                                    width: 1.0,
                                  )
                                : BorderSide.none,
                          ),
                          clipBehavior: Clip.antiAlias,
                          child: SizedBox(
                            key: const ValueKey('ptilo_search_bar_face'),
                            height: widget.isCompact ? 46 : 48,
                            child: Padding(
                              padding: const EdgeInsets.only(left: 8, right: 6),
                              child: Row(
                                children: [
                                  PtiloSearchTypeSwitcher(
                                    selectedType: widget.searchType,
                                    onSelectType: widget.onSearchTypeChange,
                                  ),
                                  const SizedBox(width: 6),
                                  Expanded(
                                    child: VenireSearchHost(
                                      child: SearchField(
                                        key: const ValueKey(
                                          'ptilo_search_input',
                                        ),
                                        controller: widget.queryTextController,
                                        focusNode: _focusNode,
                                        height: widget.isCompact ? 40 : 42,
                                        hintText:
                                            widget
                                                    .controller
                                                    .activeSearchSourceId ==
                                                'fapello'
                                            ? '输入模特 slug（如 anna-model）浏览其作品…'
                                            : widget.searchType
                                                  .placeholderForMode(
                                                    widget.searchMode,
                                                  ),
                                        onChanged: (v) {
                                          if (v.isEmpty) {
                                            widget.onClear();
                                          } else {
                                            widget.onDraftChanged(v);
                                          }
                                        },
                                        onSubmitted: () {
                                          _hideOverlayNow();
                                          _focusNode.unfocus();
                                          widget.onSubmit();
                                        },
                                      ),
                                    ),
                                  ),
                                  const SizedBox(width: 4),
                                  if (energy != null)
                                    DecoratedBox(
                                      decoration: BoxDecoration(
                                        borderRadius: BorderRadius.circular(
                                          999,
                                        ),
                                        gradient: LinearGradient(
                                          begin: Alignment.topLeft,
                                          end: Alignment.bottomRight,
                                          colors: [
                                            energy.primaryAccent,
                                            energy.primaryHighlight,
                                          ],
                                        ),
                                        boxShadow: [
                                          BoxShadow(
                                            color: energy.primaryAccent
                                                .withValues(alpha: 0.36),
                                            blurRadius: 10,
                                            offset: const Offset(0, 2),
                                          ),
                                        ],
                                      ),
                                      child: FilledButton(
                                        key: const ValueKey(
                                          'ptilo_search_submit_btn',
                                        ),
                                        onPressed: widget.isLoading
                                            ? null
                                            : () {
                                                _focusNode.unfocus();
                                                widget.onSubmit();
                                              },
                                        style: FilledButton.styleFrom(
                                          backgroundColor: Colors.transparent,
                                          shadowColor: Colors.transparent,
                                          foregroundColor: Colors.white,
                                          elevation: 0,
                                          shape: const StadiumBorder(),
                                          padding: EdgeInsets.symmetric(
                                            horizontal: widget.isCompact
                                                ? 15
                                                : 17,
                                          ),
                                          minimumSize: Size.zero,
                                          fixedSize: const Size.fromHeight(34),
                                          visualDensity: VisualDensity.standard,
                                          tapTargetSize:
                                              MaterialTapTargetSize.padded,
                                          textStyle: textTheme.labelLarge
                                              ?.copyWith(
                                                fontWeight: FontWeight.w700,
                                              ),
                                        ),
                                        child: Text(
                                          widget.searchType ==
                                                  PtiloSearchType.urlJump
                                              ? t.ptilo.search_go_to
                                              : t.ptilo.search,
                                        ),
                                      ),
                                    )
                                  else
                                    FilledButton(
                                      key: const ValueKey(
                                        'ptilo_search_submit_btn',
                                      ),
                                      onPressed: widget.isLoading
                                          ? null
                                          : () {
                                              _focusNode.unfocus();
                                              widget.onSubmit();
                                            },
                                      style: FilledButton.styleFrom(
                                        shape: const StadiumBorder(),
                                        padding: EdgeInsets.symmetric(
                                          horizontal: widget.isCompact
                                              ? 14
                                              : 16,
                                        ),
                                        minimumSize: Size.zero,
                                        fixedSize: const Size.fromHeight(34),
                                        visualDensity: VisualDensity.standard,
                                        tapTargetSize:
                                            MaterialTapTargetSize.padded,
                                        textStyle: textTheme.labelLarge
                                            ?.copyWith(
                                              fontWeight: FontWeight.w600,
                                            ),
                                      ),
                                      child: Text(
                                        widget.searchType ==
                                                PtiloSearchType.urlJump
                                            ? t.ptilo.search_go_to
                                            : t.ptilo.search,
                                      ),
                                    ),
                                ],
                              ),
                            ),
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
              ),
              if (widget.trailingAccessory != null) ...[
                const SizedBox(width: 8),
                widget.trailingAccessory!,
              ],
            ],
          ),
        ),
        if (widget.smartSuggestions.isNotEmpty) ...[
          const SizedBox(height: 8),
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: Row(
              children: [
                for (var i = 0; i < widget.smartSuggestions.length; i++) ...[
                  if (i > 0) const SizedBox(width: 8),
                  _SmartSuggestionCapsule(
                    suggestion: widget.smartSuggestions[i],
                    onTap: () => widget.onSelectSmartSuggestion(
                      widget.smartSuggestions[i],
                    ),
                  ),
                ],
              ],
            ),
          ),
        ],
        if (shouldShowChipTray) ...[
          const SizedBox(height: 8),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              ...widget.leadingTrayChips,
              if (widget.onSavePreset != null)
                VenireSelectablePill(
                  key: const ValueKey('ptilo_search_save_preset_chip'),
                  selected: true,
                  icon: Icons.bookmark_add_outlined,
                  label: '存为预设',
                  selectedColor: scheme.primaryContainer,
                  selectedForegroundColor: scheme.onPrimaryContainer,
                  onTap: widget.onSavePreset!,
                ),
              for (final chip in visibleChips)
                VenireSelectablePill(
                  selected: false,
                  label: chip,
                  unselectedColor: scheme.secondaryContainer,
                  unselectedForegroundColor: scheme.onSecondaryContainer,
                  trailing: Icon(
                    Icons.close_rounded,
                    size: 16,
                    color: scheme.onSecondaryContainer,
                  ),
                  onTap: () => widget.onRemoveChip(chip),
                ),
            ],
          ),
        ],
      ],
    );
  }
}

/// 1:1 对齐 `PtiloSearchTypeSwitcher`：搜索条最左侧 6 模式胶囊下拉菜单。
class PtiloSearchTypeSwitcher extends StatelessWidget {
  const PtiloSearchTypeSwitcher({
    super.key,
    required this.selectedType,
    required this.onSelectType,
  });

  final PtiloSearchType selectedType;
  final ValueChanged<PtiloSearchType> onSelectType;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return VenireMoreMenuButton(
      key: const ValueKey('ptilo_search_type_switcher'),
      tooltip: '当前搜索模式: ${selectedType.title}，点击切换模式',
      placement: PopupPlacement.overAnchorStart,
      itemsBuilder: (context) => [
        for (final type in PtiloSearchType.values)
          VenireMoreMenuItem(
            icon: type.icon,
            label: type.title,
            subtitle: type.description,
            checked: type == selectedType,
            onPressed: () => onSelectType(type),
          ),
      ],
      child: Material(
        color: scheme.surfaceBright,
        shape: const StadiumBorder(),
        clipBehavior: Clip.antiAlias,
        child: SizedBox(
          height: 32,
          child: Padding(
            padding: const EdgeInsets.only(left: 8, right: 6),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(selectedType.icon, size: 16, color: scheme.primary),
                const SizedBox(width: 4),
                Text(
                  selectedType.shortLabel,
                  style: textTheme.labelMedium?.copyWith(
                    fontWeight: FontWeight.w600,
                    color: scheme.onSurface,
                  ),
                ),
                const SizedBox(width: 2),
                Icon(
                  Icons.keyboard_arrow_down_rounded,
                  size: 14,
                  color: scheme.onSurfaceVariant,
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _SmartSuggestionCapsule extends StatelessWidget {
  const _SmartSuggestionCapsule({
    required this.suggestion,
    required this.onTap,
  });

  final PtiloSearchSmartSuggestion suggestion;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Material(
      color: scheme.secondaryContainer,
      shape: const StadiumBorder(),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: SizedBox(
          height: 32,
          child: Padding(
            padding: const EdgeInsets.only(left: 10, right: 12),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(
                  suggestion.icon,
                  size: 15,
                  color: scheme.onSecondaryContainer,
                ),
                const SizedBox(width: 6),
                Text(
                  suggestion.label,
                  style: Theme.of(context).textTheme.labelMedium?.copyWith(
                    color: scheme.onSecondaryContainer,
                    fontWeight: FontWeight.w500,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// 1:1 对齐原版 `PtiloAdaptiveSegmentedTabs`（插画 / 画师 / 小说 连接式胶囊组）。
class PtiloSearchModeTabs extends StatelessWidget {
  const PtiloSearchModeTabs({
    super.key,
    required this.selectedMode,
    required this.onSelectMode,
  });

  final int selectedMode;
  final ValueChanged<int> onSelectMode;

  @override
  Widget build(BuildContext context) {
    if (Theme.of(context).extension<VenireEnergyTheme>() != null) {
      // 宽屏结果行里本组件直接位于 Row 中（无界宽度），expand 会让内部 flex 子项
      // 在无界约束下布局失败，连锁触发 semantics.parentDataDirty 并导致搜索结果页黑屏。
      return LayoutBuilder(
        builder: (context, constraints) => VenireSegmentedTabs<int>(
          expand: constraints.hasBoundedWidth,
          selected: selectedMode,
          onSelected: onSelectMode,
          items: const [
            VenireSegmentItem(
              value: 0,
              label: '插画',
              icon: Icons.palette_rounded,
            ),
            VenireSegmentItem(
              value: 1,
              label: '画师',
              icon: Icons.person_rounded,
            ),
            VenireSegmentItem(
              value: 2,
              label: '小说',
              icon: Icons.menu_book_rounded,
            ),
          ],
        ),
      );
    }
    // 窄槽位（如与筛选按钮同行、约 200dp）下自然宽度可能略超，
    // 横向可滚动以避免 RenderFlex 溢出，与 PtiloBooruFeedModeStrip 一致。
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      child: ConnectedButtonGroup.singleSelect<int>(
        size: ConnectedButtonSize.xs,
        height: kPtiloConnectedTabHeight,
        selected: selectedMode,
        options: const [
          ConnectedButtonOption<int>(
            value: 0,
            icon: Icon(Icons.palette_rounded, size: 16),
            label: Text('插画'),
          ),
          ConnectedButtonOption<int>(
            value: 1,
            icon: Icon(Icons.person_rounded, size: 16),
            label: Text('画师'),
          ),
          ConnectedButtonOption<int>(
            value: 2,
            icon: Icon(Icons.menu_book_rounded, size: 16),
            label: Text('小说'),
          ),
        ],
        onChanged: onSelectMode,
      ),
    );
  }
}

/// 1:1 复刻原版 `SharedSearchSourceScopeStrip`：
/// - 第 1 行：图源下拉选择器 + 本地采集池 / 图源显隐 / 标签工作台 / 关注与订阅 AssistChip；
/// - 若已继承 Prisma 外部站点，同时展示可点击站点胶囊与跨源标识；
/// - 第 2 行：媒体类型胶囊筛选（全部 / 插画 / 漫画 / 动图 / 小说）。
class PtiloSearchSourceScopeStrip extends StatelessWidget {
  const PtiloSearchSourceScopeStrip({
    super.key,
    required this.controller,
    this.onOpenLocalPools,
    this.onOpenVisibilitySettings,
    required this.onOpenTagWorkspace,
    required this.onOpenSubscriptions,
    this.showExternalOverview = true,
    this.showMediaFilter = true,
  });

  final PtiloWorkspaceController controller;
  final VoidCallback? onOpenLocalPools;
  final VoidCallback? onOpenVisibilitySettings;
  final VoidCallback onOpenTagWorkspace;
  final VoidCallback onOpenSubscriptions;
  final bool showExternalOverview;
  final bool showMediaFilter;

  String _activeSourceLabel() {
    if (controller.activeSearchSourceId == 'pixiv') return 'Pixiv';
    if (controller.activeSearchSourceId == 'all_prisma') return '跨源统一';
    for (final s in controller.enabledExternalSources) {
      if (s.descriptor.id == controller.activeSearchSourceId) {
        return s.descriptor.displayName;
      }
    }
    return controller.sourceCapabilities.displayNameOf(
      controller.activeSearchSourceId,
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final hasExternal = controller.inheritedExternalSources.isNotEmpty;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: Row(
            children: [
              VenireExpandableSheetButton(
                buttonKey: const ValueKey('ptilo_source_scope_expand_btn'),
                icon: Icons.tune_rounded,
                activeIcon: Icons.tune_rounded,
                label: '图源',
                tooltip: '展开图源、媒体类型与搜索工具',
                active:
                    !controller.sourceCapabilities.isPixivBacked(
                      controller.activeSearchSourceId,
                    ) ||
                    controller.searchMediaType != PtiloMediaLens.all,
                height: 36,
                horizontalPadding: 12,
                iconSize: 16,
                sheetTitle: '图源与搜索工具',
                sheetBuilder: (sheetContext, scrollController) =>
                    PtiloSearchSourceScopeSheet(
                      controller: controller,
                      sheetContext: sheetContext,
                      scrollController: scrollController,
                      hasExternal: hasExternal,
                      showMediaFilter: showMediaFilter,
                      onOpenLocalPools: onOpenLocalPools,
                      onOpenVisibilitySettings: onOpenVisibilitySettings,
                      onOpenTagWorkspace: onOpenTagWorkspace,
                      onOpenSubscriptions: onOpenSubscriptions,
                    ),
              ),
              const SizedBox(width: 8),
              VenireMoreMenuButton(
                key: const ValueKey('ptilo_source_selector_dropdown'),
                tooltip: '切换搜索图源',
                placement: PopupPlacement.overAnchorStart,
                itemsBuilder: (context) => [
                  VenireMoreMenuItem(
                    key: const ValueKey('ptilo_src_pixiv'),
                    icon: Icons.palette_outlined,
                    label: 'Pixiv',
                    checked: controller.activeSearchSourceId == 'pixiv',
                    onPressed: () => controller.selectSearchSource('pixiv'),
                  ),
                  if (hasExternal) ...[
                    VenireMoreMenuItem(
                      key: const ValueKey('ptilo_src_all_prisma'),
                      icon: Icons.hub_outlined,
                      label: '跨源统一（全部启用）',
                      checked: controller.activeSearchSourceId == 'all_prisma',
                      onPressed: () =>
                          controller.selectSearchSource('all_prisma'),
                    ),
                    for (
                      var i = 0;
                      i < controller.enabledExternalSources.length;
                      i++
                    )
                      VenireMoreMenuItem(
                        key: ValueKey(
                          'ptilo_src_${controller.enabledExternalSources[i].descriptor.id}',
                        ),
                        icon: Icons.public_rounded,
                        label: controller
                            .enabledExternalSources[i]
                            .descriptor
                            .displayName,
                        checked:
                            controller.activeSearchSourceId ==
                            controller.enabledExternalSources[i].descriptor.id,
                        dividerBefore: i == 0,
                        onPressed: () => controller.selectSearchSource(
                          controller.enabledExternalSources[i].descriptor.id,
                        ),
                      ),
                  ],
                ],
                child: Material(
                  color: scheme.secondaryContainer,
                  shape: const StadiumBorder(),
                  clipBehavior: Clip.antiAlias,
                  child: SizedBox(
                    height: 36,
                    child: Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 14),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Text(
                            _activeSourceLabel(),
                            style: textTheme.labelLarge?.copyWith(
                              color: scheme.onSecondaryContainer,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                          const SizedBox(width: 2),
                          Icon(
                            Icons.keyboard_arrow_down_rounded,
                            size: 16,
                            color: scheme.onSecondaryContainer,
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
              ),
              if (hasExternal &&
                  controller.activeSearchSourceId == 'all_prisma') ...[
                const SizedBox(width: 8),
                VenireSelectablePill(
                  key: const ValueKey('ptilo_search_md5_dedupe_chip'),
                  label: t.ptilo.md5_dedupe,
                  selected: controller.prismaDeduplicateByMd5,
                  onTap: () => controller.togglePrismaMd5Deduplication(
                    !controller.prismaDeduplicateByMd5,
                  ),
                ),
              ],
              if (showMediaFilter) ...[
                const SizedBox(width: 12),
                for (final (lensIdx, lens)
                    in PtiloMediaLens.values.indexed) ...[
                  Builder(
                    builder: (context) {
                      final energy = Theme.of(context)
                          .extension<VenireEnergyTheme>();
                      final family = energy != null
                          ? VenireEnergyAccentFamily.forIndex(lensIdx)
                          : null;
                      final isSelected = controller.searchMediaType == lens;
                      return VenireSelectablePill(
                        key: ValueKey('ptilo_search_media_${lens.apiValue}'),
                        label: switch (lens) {
                          PtiloMediaLens.all => t.ptilo.all,
                          PtiloMediaLens.illust => t.ptilo.search_media_illust,
                          PtiloMediaLens.manga => t.ptilo.manga,
                          PtiloMediaLens.ugoira => t.ptilo.search_media_ugoira,
                          PtiloMediaLens.novel => t.ptilo.novel,
                        },
                        selected: isSelected,
                        selectedColor: family?.topColor,
                        selectedForegroundColor: family?.onPillForeground,
                        // Keep the CMP's 32 dp face.
                        minHeight: 32,
                        onTap: () => controller.setSearchMediaType(lens),
                      );
                    },
                  ),
                  const SizedBox(width: 6),
                ],
              ],
            ],
          ),
        ),
      ],
    );
  }
}

/// 1:1 复刻原版 `SharedSearchWarningsBanner`：跨源/Booru 能力限制与降级提示条。
class PtiloSearchWarningsBanner extends StatelessWidget {
  const PtiloSearchWarningsBanner({super.key, required this.warnings});

  final List<String> warnings;

  @override
  Widget build(BuildContext context) {
    if (warnings.isEmpty) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Material(
      key: const ValueKey('ptilo_search_warnings_banner'),
      color: scheme.secondaryContainer.withValues(alpha: 0.72),
      borderRadius: BorderRadius.circular(12),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          mainAxisSize: MainAxisSize.min,
          children: [
            for (var i = 0; i < warnings.take(3).length; i++) ...[
              if (i > 0) const SizedBox(height: 2),
              Text(
                warnings[i],
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: textTheme.bodySmall?.copyWith(
                  color: scheme.onSecondaryContainer,
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

/// 1:1 对齐原版 `SaveOrUpdatePresetDialog`：保存或覆盖更新搜索预设弹窗。
Future<void> showSaveOrUpdatePresetDialog(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required String currentQuery,
}) {
  final existing = controller.searchPresets;
  var updateExisting =
      controller.activeSearchPresetId != null &&
      existing.any((p) => p.id == controller.activeSearchPresetId);
  var selectedTargetId =
      existing
          .where((p) => p.id == controller.activeSearchPresetId)
          .firstOrNull
          ?.id ??
      existing.firstOrNull?.id;
  final nameCtrl = TextEditingController(
    text: updateExisting
        ? (existing.where((p) => p.id == selectedTargetId).firstOrNull?.name ??
              currentQuery.trim())
        : currentQuery.trim(),
  );
  var autoCheck = true;

  return showVenireOverlay<void>(
    context: context,
    builder: (context) => StatefulBuilder(
      builder: (context, setState) {
        final scheme = Theme.of(context).colorScheme;
        return VenireDialogShell(
          icon: Icons.bookmark_add_outlined,
          title: updateExisting ? '更新搜索预设' : '保存搜索预设',
          maxWidth: 460,
          actions: [
            TextButton(
              onPressed: () => Navigator.of(context).pop(),
              child: const Text('取消'),
            ),
            FilledButton(
              onPressed: currentQuery.trim().isEmpty
                  ? null
                  : () {
                      controller.saveSearchPreset(
                        name: nameCtrl.text,
                        query: currentQuery,
                        autoCheck: autoCheck,
                        updatePresetId: updateExisting
                            ? selectedTargetId
                            : null,
                      );
                      Navigator.of(context).pop();
                    },
              child: Text(updateExisting ? '更新预设' : '保存预设'),
            ),
          ],
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (existing.isNotEmpty) ...[
                ConnectedButtonGroup.singleSelect<bool>(
                  equalWidth: true,
                  size: ConnectedButtonSize.s,
                  height: kPtiloConnectedTabHeight,
                  selected: updateExisting,
                  options: const [
                    ConnectedButtonOption<bool>(
                      value: false,
                      label: Text('新建预设'),
                    ),
                    ConnectedButtonOption<bool>(
                      value: true,
                      label: Text('更新已有'),
                    ),
                  ],
                  onChanged: (v) => setState(() => updateExisting = v),
                ),
                const SizedBox(height: 12),
              ],
              if (updateExisting && existing.isNotEmpty) ...[
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    for (final p in existing)
                      VenireSelectablePill(
                        label: p.name,
                        selected: p.id == selectedTargetId,
                        onTap: () => setState(() {
                          selectedTargetId = p.id;
                          nameCtrl.text = p.name;
                        }),
                      ),
                  ],
                ),
                const SizedBox(height: 10),
              ],
              TextField(
                controller: nameCtrl,
                decoration: const InputDecoration(
                  labelText: '预设名称',
                  border: OutlineInputBorder(),
                  isDense: true,
                ),
              ),
              const SizedBox(height: 10),
              Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          '自动检查结果数量更新',
                          style: Theme.of(context).textTheme.bodyMedium,
                        ),
                        Text(
                          '进入搜索页时自动静默检查是否有新作品入库',
                          style: Theme.of(context).textTheme.bodySmall
                              ?.copyWith(color: scheme.onSurfaceVariant),
                        ),
                      ],
                    ),
                  ),
                  VenireSwitch(
                    value: autoCheck,
                    onChanged: (v) => setState(() => autoCheck = v),
                  ),
                ],
              ),
            ],
          ),
        );
      },
    ),
  );
}
