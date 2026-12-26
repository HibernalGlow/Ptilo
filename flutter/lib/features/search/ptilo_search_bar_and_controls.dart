import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_flutter/core/ptilo_native_drag.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_browser/venire_browser.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_search/venire_search.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_booru_search_input.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_smart_router.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_source_scope_sheet.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_syntax_guide.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_translation_scope.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_browser_bubble.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

import 'ptilo_search_preset_edit_dialog.dart';
import '../../shell/ptilo_site_strings.dart';

part 'ptilo_search_scope_controls.dart';
part 'ptilo_search_type_controls.dart';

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
    this.leadingAccessory,
    this.idleTrailingAction,
    this.compactResultsStyle = false,
    this.isQueryDirty = false,
    this.leadingTrayChips = const <Widget>[],
    this.booruChipMode = false,
    this.onToggleBooruChipMode,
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
  final Widget? leadingAccessory;
  final Widget? idleTrailingAction;
  final bool compactResultsStyle;
  final bool isQueryDirty;

  /// 与「存为预设 / 标签」同排渲染的前置胶囊（如激活筛选摘要），避免单独占行。
  final List<Widget> leadingTrayChips;

  /// Booru 站点是否处于「胶囊单标签输入」模式（输入框内直接打空格即多词标签）。
  final bool booruChipMode;

  /// 切换 Booru 胶囊模式与原始语法模式（仅 Booru 站点传入）。
  final VoidCallback? onToggleBooruChipMode;

  @override
  State<PtiloSearchBar> createState() => _PtiloSearchBarState();
}

class _PtiloSearchBarState extends State<PtiloSearchBar> {
  final OverlayPortalController _overlayController = OverlayPortalController();
  final LayerLink _layerLink = LayerLink();
  final FocusNode _focusNode = FocusNode();
  final Object _tapRegionGroupId = Object();

  bool _hasFocus = false;
  double _anchorWidth = 320;
  bool _syncScheduled = false;
  bool _active = true;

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
  void deactivate() {
    _active = false;
    super.deactivate();
  }

  @override
  void activate() {
    super.activate();
    _active = true;
    _scheduleOverlaySync(rebuildIfShowing: true);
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
      widget.controller.fetchAutocomplete(
        widget.queryTextController.text,
        booruChipMode: widget.booruChipMode,
      );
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

  bool get _isBooruSource =>
      isBooruTagSearchSource(widget.controller.activeSearchSourceId);

  String _displayChipLabel(BuildContext context, String chip) {
    final translated = ptiloSearchDisplayTerm(context, chip);
    if (_isBooruSource && translated == ptiloSearchCleanTerm(chip)) {
      return formatBooruTagForDisplay(chip);
    }
    return translated;
  }

  String _currentDraftWord() {
    final raw = widget.queryTextController.text;
    if (_isBooruSource) {
      final candidates = extractBooruAutocompleteCandidates(
        raw,
        chipMode: widget.booruChipMode,
      );
      if (candidates.isNotEmpty) return candidates.first.query;
    }
    return PtiloWorkspaceSearchActions.extractAutocompleteLastWord(raw);
  }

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
      // A retained search bar can be deactivated before this callback runs.
      if (!mounted || !_active) return;
      final width = _layerLink.leaderSize?.width;
      if (width != null && width > 0) _anchorWidth = width;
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

  void _submit() {
    _hideOverlayNow();
    _focusNode.unfocus();
    widget.onSubmit();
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
    var idx = lowerText.indexOf(lowerQuery);
    var matchLen = query.length;
    if (idx < 0 && (lowerQuery.contains('_') || lowerQuery.contains(' '))) {
      final alt = lowerQuery.contains('_')
          ? lowerQuery.replaceAll('_', ' ')
          : lowerQuery.replaceAll(' ', '_');
      idx = lowerText.indexOf(alt);
      matchLen = alt.length;
    }
    if (idx < 0) {
      return Text(
        text,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
        style: baseStyle,
      );
    }
    final end = idx + matchLen;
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
        child: TextFieldTapRegion(
          child: TapRegion(
            groupId: _tapRegionGroupId,
            onTapOutside: (_) => _dismissDropdown(),
            child: Focus(
              canRequestFocus: false,
              descendantsAreFocusable: false,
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
                          canRequestFocus: false,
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
                                GlyphIcon(
                                  AppGlyphs.search,
                                  size: 18,
                                  color: scheme.primary,
                                ),
                                const SizedBox(width: 10),
                                Expanded(
                                  child: Text(
                                    _isBooruSource && widget.booruChipMode
                                        ? '添加并搜索 “${formatBooruTagForDisplay(draftWord)}”'
                                        : '搜索 “${_isBooruSource ? formatBooruTagForDisplay(draftWord) : draftWord}”',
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
                          VenireDivider(
                            height: 1,
                            color: scheme.outlineVariant.withValues(
                              alpha: 0.24,
                            ),
                          ),
                      ],
                      for (var i = 0; i < suggestions.length; i++) ...[
                        if (i > 0)
                          VenireDivider(
                            height: 1,
                            indent: 40,
                            color: scheme.outlineVariant.withValues(
                              alpha: 0.16,
                            ),
                          ),
                        Builder(
                          builder: (context) {
                            final tag = suggestions[i];
                            final translated = ptiloSearchSubtitleTranslation(
                              context,
                              tag.name,
                              officialTranslation: tag.translatedName,
                            );
                            final showTranslated =
                                translated != null &&
                                translated.isNotEmpty &&
                                translated != tag.name;
                            return InkWell(
                              key: ValueKey(
                                'ptilo_autocomplete_item_${tag.name}',
                              ),
                              canRequestFocus: false,
                              onTap: () {
                                _hideOverlayNow();
                                _focusNode.unfocus();
                                widget.onSelectAutocomplete(tag.name);
                              },
                              onLongPress: () =>
                                  ptiloSearchInspectTag(context, tag.name),
                              child: Padding(
                                padding: const EdgeInsets.fromLTRB(14, 7, 6, 7),
                                child: Row(
                                  children: [
                                    GlyphIcon(
                                      AppGlyphs.sell,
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
                                          Row(
                                            children: [
                                              Flexible(
                                                child: _buildHighlightedText(
                                                  context,
                                                  text: _isBooruSource
                                                      ? formatBooruTagForDisplay(
                                                          tag.name,
                                                        )
                                                      : tag.name,
                                                  query: draftWord,
                                                  baseStyle:
                                                      textTheme.bodyMedium,
                                                  highlightColor:
                                                      scheme.primary,
                                                ),
                                              ),
                                              PtiloSearchTagMetaIcons(
                                                rawTerm: tag.name,
                                                color: scheme.onSurfaceVariant,
                                              ),
                                            ],
                                          ),
                                          if (showTranslated)
                                            _buildHighlightedText(
                                              context,
                                              text: '译：$translated',
                                              query: draftWord,
                                              baseStyle: textTheme.bodySmall
                                                  ?.copyWith(
                                                    color:
                                                        scheme.onSurfaceVariant,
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
                                      icon: const GlyphIcon(
                                        AppGlyphs.add,
                                        size: 17,
                                      ),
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
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final energy = Theme.of(context).extension<VenireEnergyTheme>();
    final textTheme = Theme.of(context).textTheme;
    final visibleChips = widget.searchType.supportsTagChips
        ? widget.chips
        : const <String>[];
    final shouldShowChipTray =
        widget.showChipTray &&
        (visibleChips.isNotEmpty ||
            widget.onSavePreset != null ||
            widget.leadingTrayChips.isNotEmpty);

    return PtiloSearchDrop(
      onDraft: (text) {
        widget.queryTextController.value = TextEditingValue(
          text: text,
          selection: TextSelection.collapsed(offset: text.length),
        );
        widget.onDraftChanged(text);
      },
      child: _buildContents(
        context,
        scheme,
        energy,
        textTheme,
        visibleChips,
        shouldShowChipTray,
      ),
    );
  }

  Widget _buildContents(
    BuildContext context,
    ColorScheme scheme,
    VenireEnergyTheme? energy,
    TextTheme textTheme,
    List<String> visibleChips,
    bool shouldShowChipTray,
  ) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        OverlayPortal(
          controller: _overlayController,
          overlayChildBuilder: _buildDropdownOverlay,
          child: Row(
            children: [
              if (widget.compactResultsStyle &&
                  widget.leadingAccessory != null) ...[
                widget.leadingAccessory!,
                const SizedBox(width: 6),
              ],
              Expanded(
                child: TextFieldTapRegion(
                  child: TapRegion(
                    groupId: _tapRegionGroupId,
                    child: CompositedTransformTarget(
                      link: _layerLink,
                      child: VenireEnergyHaloDecorator(
                        active: _hasFocus,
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
                            height: widget.compactResultsStyle
                                ? 44
                                : (widget.isCompact ? 46 : 48),
                            child: Padding(
                              padding: const EdgeInsets.only(left: 8, right: 6),
                              child: Row(
                                children: [
                                  PtiloSearchTypeSwitcher(
                                    selectedType: widget.searchType,
                                    onSelectType: widget.onSearchTypeChange,
                                    iconOnlyWhenDefault: widget.isCompact,
                                    compact: widget.isCompact,
                                  ),
                                  const SizedBox(width: 6),
                                  Expanded(
                                    child: VenireSearchHost(
                                      child: ListenableBuilder(
                                        listenable: widget.queryTextController,
                                        builder: (context, _) {
                                          final empty = widget
                                              .queryTextController
                                              .text
                                              .isEmpty;
                                          final hintText =
                                              _isBooruSource &&
                                                  widget.booruChipMode
                                              ? '输入单个标签（直接打空格如 blue eyes，回车添加）…'
                                              : ptiloExternalSearchHint(
                                                      widget
                                                          .controller
                                                          .activeSearchSourceId,
                                                    ) ??
                                                    (widget
                                                                .controller
                                                                .activeSearchSourceId ==
                                                            'fapello'
                                                        ? '输入模特 slug（如 anna-model）浏览其作品…'
                                                        : widget.searchType
                                                              .placeholderForMode(
                                                                widget
                                                                    .searchMode,
                                                              ));
                                          return TextField(
                                            key: const ValueKey(
                                              'ptilo_search_input',
                                            ),
                                            controller:
                                                widget.queryTextController,
                                            focusNode: _focusNode,
                                            maxLines: 1,
                                            textAlignVertical:
                                                TextAlignVertical.center,
                                            textInputAction:
                                                TextInputAction.search,
                                            inputFormatters: [
                                              LengthLimitingTextInputFormatter(
                                                256,
                                              ),
                                            ],
                                            contextMenuBuilder: browserTextMenu(
                                              label: browserLabel(context),
                                              onOpen: (uri) =>
                                                  openPtiloBrowserBubble(
                                                    context,
                                                    widget.controller.bubbles,
                                                    initialUrl: uri,
                                                  ),
                                            ),
                                            onChanged: (value) => value.isEmpty
                                                ? widget.onClear()
                                                : widget.onDraftChanged(value),
                                            onSubmitted: (_) => _submit(),
                                            decoration: InputDecoration(
                                              constraints:
                                                  BoxConstraints.tightFor(
                                                    height: widget.isCompact
                                                        ? 40
                                                        : 42,
                                                  ),
                                              hintText: hintText,
                                              border: InputBorder.none,
                                              enabledBorder: InputBorder.none,
                                              focusedBorder: InputBorder.none,
                                              contentPadding:
                                                  widget.compactResultsStyle
                                                  ? EdgeInsetsDirectional.only(
                                                      start: 2,
                                                      end: empty ? 8 : 0,
                                                    )
                                                  : EdgeInsetsDirectional.only(
                                                      end: empty ? 12 : 0,
                                                    ),
                                              prefixIcon:
                                                  widget.compactResultsStyle
                                                  ? null
                                                  : const Padding(
                                                      padding:
                                                          EdgeInsetsDirectional.only(
                                                            start: 12,
                                                          ),
                                                      child: GlyphIcon(
                                                        AppGlyphs.search,
                                                        size: 20,
                                                      ),
                                                    ),
                                              prefixIconConstraints:
                                                  widget.compactResultsStyle
                                                  ? null
                                                  : const BoxConstraints.tightFor(
                                                      width: 41,
                                                    ),
                                              suffixIcon: empty
                                                  ? null
                                                  : SizedBox(
                                                      width:
                                                          widget.compactResultsStyle
                                                          ? 36
                                                          : 49,
                                                      child: IconButton(
                                                        padding:
                                                            widget.compactResultsStyle
                                                            ? EdgeInsets.zero
                                                            : null,
                                                        onPressed: () {
                                                          widget
                                                              .queryTextController
                                                              .clear();
                                                          widget.onClear();
                                                        },
                                                        icon: const GlyphIcon(
                                                          AppGlyphs.close,
                                                          size: 18,
                                                        ),
                                                      ),
                                                    ),
                                              suffixIconConstraints:
                                                  const BoxConstraints(),
                                            ),
                                          );
                                        },
                                      ),
                                    ),
                                  ),
                                  if (widget.onToggleBooruChipMode != null) ...[
                                    const SizedBox(width: 4),
                                    Tooltip(
                                      message: widget.booruChipMode
                                          ? '胶囊模式：输入框直接打空格输入多词标签（点击切换原始语法）'
                                          : '原始语法模式：空格分隔多标签，支持直接手写语法（点击切换胶囊输入）',
                                      child: InkWell(
                                        key: const ValueKey(
                                          'ptilo_booru_input_mode_toggle',
                                        ),
                                        borderRadius: BorderRadius.circular(
                                          999,
                                        ),
                                        onTap: widget.onToggleBooruChipMode,
                                        child: Container(
                                          padding: const EdgeInsets.symmetric(
                                            horizontal: 8,
                                            vertical: 4,
                                          ),
                                          decoration: ShapeDecoration(
                                            color: widget.booruChipMode
                                                ? scheme.secondaryContainer
                                                : scheme
                                                      .surfaceContainerHighest,
                                            shape: const StadiumBorder(),
                                          ),
                                          child: Text(
                                            widget.booruChipMode ? '胶囊' : '语法',
                                            style: textTheme.labelSmall
                                                ?.copyWith(
                                                  fontWeight: FontWeight.w700,
                                                  color: widget.booruChipMode
                                                      ? scheme
                                                            .onSecondaryContainer
                                                      : scheme.onSurfaceVariant,
                                                ),
                                          ),
                                        ),
                                      ),
                                    ),
                                  ],
                                  const SizedBox(width: 4),
                                  if (widget.compactResultsStyle &&
                                      widget.idleTrailingAction != null)
                                    AnimatedSwitcher(
                                      duration: VenireMotion.fastEffects,
                                      switchInCurve:
                                          VenireMotion.fastSpatialCurve,
                                      switchOutCurve: Curves.easeOutCubic,
                                      child:
                                          (_hasFocus || widget.isQueryDirty)
                                          ? FilledButton(
                                              key: const ValueKey(
                                                'ptilo_search_submit_btn',
                                              ),
                                              onPressed: widget.isLoading
                                                  ? null
                                                  : _submit,
                                              style: FilledButton.styleFrom(
                                                shape: const StadiumBorder(),
                                                padding: EdgeInsets.symmetric(
                                                  horizontal: widget.isCompact
                                                      ? 12
                                                      : 16,
                                                ),
                                                minimumSize: Size.zero,
                                                fixedSize: const Size.fromHeight(
                                                  32,
                                                ),
                                                visualDensity:
                                                    VisualDensity.standard,
                                                tapTargetSize:
                                                    MaterialTapTargetSize
                                                        .shrinkWrap,
                                                textStyle: textTheme.labelMedium
                                                    ?.copyWith(
                                                      fontWeight:
                                                          FontWeight.w600,
                                                    ),
                                              ),
                                              child: Text(
                                                widget.searchType ==
                                                        PtiloSearchType.urlJump
                                                    ? t.ptilo.search_go_to
                                                    : t.ptilo.search,
                                              ),
                                            )
                                          : KeyedSubtree(
                                              key: const ValueKey(
                                                'ptilo_search_idle_trailing',
                                              ),
                                              child: widget.idleTrailingAction!,
                                            ),
                                    )
                                  else
                                    FilledButton(
                                      key: const ValueKey(
                                        'ptilo_search_submit_btn',
                                      ),
                                      onPressed: widget.isLoading
                                          ? null
                                          : _submit,
                                      style: FilledButton.styleFrom(
                                        shape: const StadiumBorder(),
                                        padding: EdgeInsets.symmetric(
                                          horizontal: widget.isCompact ? 14 : 16,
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
                GestureDetector(
                  onLongPress: () => ptiloSearchInspectTag(context, chip),
                  onSecondaryTap: () => ptiloSearchInspectTag(context, chip),
                  child: VenireSelectablePill(
                    selected: false,
                    label: _displayChipLabel(context, chip),
                    unselectedColor: scheme.secondaryContainer,
                    unselectedForegroundColor: scheme.onSecondaryContainer,
                    trailing: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        PtiloSearchTagMetaIcons(
                          rawTerm: chip,
                          color: scheme.onSecondaryContainer,
                        ),
                        const SizedBox(width: 2),
                        GlyphIcon(
                          AppGlyphs.close,
                          size: 16,
                          color: scheme.onSecondaryContainer,
                        ),
                      ],
                    ),
                    onTap: () => widget.onRemoveChip(chip),
                  ),
                ),
            ],
          ),
        ],
      ],
    );
  }
}
