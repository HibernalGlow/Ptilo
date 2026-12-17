import 'dart:async';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_media_player/venire_media_player.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_side_detail/venire_side_detail.dart';
import 'package:venire_telegram_ui/venire_telegram_ui.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import '../../shell/ptilo_structural_back_policy.dart';
import '../../shell/ptilo_top_bar.dart';
import '../../shell/ptilo_top_bar_config.dart';
import '../../shell/ptilo_top_bar_host.dart';
import '../../workspace/ptilo_card_settings_scope.dart';
import '../detail/ptilo_action_controls.dart';
import '../detail/ptilo_artist_and_tag_badges.dart';
import '../detail/ptilo_detail_live_host.dart';
import '../detail/ptilo_detail_presentation.dart';
import '../detail/ptilo_detail_toolbar_config.dart';
import '../discover/ptilo_masonry_grid.dart';
import '../discover/ptilo_social_feed_layout.dart';
import '../reader/ptilo_reader_handoff.dart';
import '../reader/ptilo_reader_collection.dart';
import '../settings/ptilo_settings_store.dart';
import '../settings/ptilo_settings_sections.dart';
import '../../workspace/ptilo_download_opener.dart';
import '../../workspace/ptilo_workspace_controller.dart';
import 'telegram_strings.dart';

part 'telegram_account.dart';
part 'telegram_chats.dart';
part 'telegram_chat_adapters.dart';
part 'telegram_chat_layout.dart';
part 'telegram_thread.dart';
part 'telegram_image.dart';
part 'telegram_work.dart';
part 'telegram_video.dart';

extension _TelegramMetrics on BuildContext {
  double get gap => CalmMetrics.of(this).compactRowVPadding;
}

typedef _Data = Map<String, Object?>;

String _code(Object error) =>
    error is PtiloBridgeError ? error.code : 'UNKNOWN';

String _errorText(BuildContext context, String code) {
  final s = context.t.ptilo;
  return switch (code) {
    'LOGIN_CHALLENGE_REQUIRED' || 'AUTHENTICATION_REQUIRED' => s.expired,
    'INVALID_OR_EXPIRED_CODE' => s.invalidCode,
    'INVALID_PASSWORD' => s.invalidPassword,
    'INVALID_ARGUMENT' => s.invalidPhone,
    'STORAGE_UNAVAILABLE' => s.storage,
    'RATE_LIMITED' => s.rate,
    'CHAT_UNAVAILABLE' => s.noChat,
    'TELEGRAM_REJECTED' => s.rejected,
    'SEND_RESULT_UNKNOWN' => s.unknown,
    'LOGOUT_FAILED' => s.logoutError,
    'SEND_FAILED' => s.failed,
    _ => s.unavailable,
  };
}

enum PtiloTelegramSection { chats, messages, account, settings }

typedef TelegramSidebarBuilder = Widget Function(
  PtiloTelegramSection? section,
  ValueChanged<PtiloTelegramSection> select,
);

typedef TelegramShellBuilder = Widget Function(
  PtiloTelegramSection? section,
  ValueChanged<PtiloTelegramSection> select,
  Widget body,
);

Widget _siteFrame({
  required BuildContext context,
  required TelegramSidebarBuilder? sidebar,
  TelegramShellBuilder? shellBuilder,
  required Widget child,
  bool embedded = false,
  Widget? bubbleStage,
  bool bubbleFocused = false,
  PtiloSettingsStore? settingsStore,
  PtiloTelegramSection? section,
  ValueChanged<PtiloTelegramSection>? select,
}) {
  final scheme = Theme.of(context).colorScheme;
  final isEmbedded = embedded || VenireViewportScope.inSwimlaneOf(context);
  final chrome = VenireWindowChromeScope.maybeOf(context);
  final chromeTopInset = isEmbedded ? 0.0 : (chrome?.topInset ?? 0);
  final contentUnderTitleBar = chrome?.contentUnderTitleBar ?? false;
  final fuseIntoSidebar = chromeTopInset > 0 && contentUnderTitleBar;
  final materialEnabled =
      settingsStore?.boolValue('appearance.sidebarMaterial', false) ?? false;
  final paneChild = bubbleStage == null
      ? child
      : VenireRetainedTabSwitcher(
          index: bubbleFocused ? 1 : 0,
          children: [
            ExcludeFocus(excluding: bubbleFocused, child: child),
            ExcludeFocus(excluding: !bubbleFocused, child: bubbleStage),
          ],
        );

  if (shellBuilder != null) {
    return shellBuilder(
      section,
      (value) => select?.call(value),
      KeyedSubtree(key: const ValueKey('telegram-content'), child: paneChild),
    );
  }

  if (sidebar == null) {
    return Scaffold(
      resizeToAvoidBottomInset: false,
      backgroundColor: scheme.surfaceContainer,
      body: chromeTopInset <= 0
          ? KeyedSubtree(
              key: const ValueKey('telegram-content'),
              child: paneChild,
            )
          : Column(
              children: [
                VenireTrafficLightsSpacer(height: chromeTopInset),
                Expanded(
                  key: const ValueKey('telegram-content'),
                  child: paneChild,
                ),
              ],
            ),
    );
  }

  final rightPane = Padding(
    padding: const EdgeInsets.only(right: 10, bottom: 10),
    child: Material(
      color: scheme.surface,
      borderRadius: BorderRadius.circular(24),
      clipBehavior: Clip.antiAlias,
      child: paneChild,
    ),
  );
  final content = Row(
    children: [
      sidebar(section, (value) => select?.call(value)),
      Expanded(
        key: const ValueKey('telegram-content'),
        child: fuseIntoSidebar
            ? Stack(
                children: [
                  Positioned.fill(child: rightPane),
                  Positioned(
                    top: 0,
                    left: 0,
                    right: 0,
                    height: chromeTopInset,
                    child: VenireTitleBarDragArea(
                      doubleTapEnabled: false,
                      child: const SizedBox.expand(),
                    ),
                  ),
                ],
              )
            : rightPane,
      ),
    ],
  );
  return Scaffold(
    resizeToAvoidBottomInset: false,
    backgroundColor: venireWindowMaterialSupported && materialEnabled
        ? Colors.transparent
        : scheme.surfaceContainer,
    body: (chromeTopInset <= 0 || fuseIntoSidebar)
        ? content
        : Column(
            children: [
              VenireTrafficLightsSpacer(height: chromeTopInset),
              Expanded(child: content),
            ],
          ),
  );
}

class PtiloTelegramPage extends StatefulWidget {
  const PtiloTelegramPage({
    super.key,
    required this.client,
    this.workspaceController,
    this.dispatcher,
    this.embedded = false,
    this.onOpenWorkInReader,
    this.onHandoffWorks,
    this.settingsStore,
    this.siteTitle,
    this.sidebar,
    this.shellBuilder,
    this.settingsBuilder,
    this.bubbleStage,
    this.bubbleFocused = false,
    this.topBarBubble,
    this.onSync,
    this.onOpenSettings,
    this.onOpenLayoutPopover,
    this.desktopMoreMenu,
    this.initialGlobalSearchQuery,
    this.initialChannelSearchId,
    this.initialChannelSearchTitle,
    this.initialChannelSearchQuery,
    this.autoOpenSearchResultsInBubble = false,
    this.initialChannelSearchKind,
  });
  final TelegramSidebarBuilder? sidebar;
  final TelegramShellBuilder? shellBuilder;
  final WidgetBuilder? settingsBuilder;
  final Widget? bubbleStage;
  final bool bubbleFocused;
  final Widget? siteTitle;
  final PtiloCoreClient client;
  final PtiloWorkspaceController? workspaceController;
  final CapabilityDispatcher? dispatcher;
  final bool embedded;
  final Future<void> Function(Map<String, Object?> item)? onOpenWorkInReader;
  final ValueChanged<PtiloReaderWorks>? onHandoffWorks;
  final PtiloSettingsStore? settingsStore;
  final Widget? topBarBubble;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final void Function([Rect? Function()? anchorOf])? onOpenLayoutPopover;
  final Widget? desktopMoreMenu;
  final String? initialGlobalSearchQuery;
  final int? initialChannelSearchId;
  final String? initialChannelSearchTitle;
  final String? initialChannelSearchQuery;
  final bool autoOpenSearchResultsInBubble;
  final String? initialChannelSearchKind;

  @override
  State<PtiloTelegramPage> createState() => _PtiloTelegramPageState();
}

enum _Step { status, phone, code, password, chats }

class _PtiloTelegramPageState extends State<PtiloTelegramPage> {
  final _input = TextEditingController();
  _Step _step = _Step.status;
  bool _busy = false;
  bool _showingSettings = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _run(widget.client.telegramStatus);
  }

  @override
  void dispose() {
    _input.dispose();
    super.dispose();
  }

  Future<void> _run(
    Future<_Data> Function() action, {
    bool logout = false,
  }) async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _error = null;
      if (logout) _step = _Step.status;
    });
    _input.clear();
    try {
      final data = await action();
      if (!mounted) return;
      _step = switch (data) {
        {'authenticated': true} || {'step': 'authorized'} => _Step.chats,
        {'step': 'code_sent'} => _Step.code,
        {'step': 'password_required'} => _Step.password,
        {'authenticated': false, 'step': null} ||
        {'loggedOut': true} => _Step.phone,
        _ => throw const FormatException(),
      };
    } catch (e) {
      if (!mounted) return;
      _error = logout ? 'LOGOUT_FAILED' : _code(e);
      if (_error == 'ALREADY_AUTHENTICATED') {
        _step = _Step.status;
        _error = null;
      } else if (_error == 'LOGIN_CHALLENGE_REQUIRED' ||
          _error == 'AUTHENTICATION_REQUIRED') {
        _step = _Step.phone;
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  void _submit() {
    final value = _input.text;
    if (value.trim().isEmpty || _busy) return;
    final client = widget.client;
    switch (_step) {
      case _Step.phone:
        _run(() => client.telegramRequestCode(value.trim()));
      case _Step.code:
        _run(() => client.telegramSubmitCode(value.trim()));
      case _Step.password:
        _run(() => client.telegramSubmitPassword(value));
      default:
        return;
    }
  }

  Future<void> _logout() async {
    final s = context.t.ptilo;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (dialog) => AlertDialog(
        title: Text(s.confirmLogout),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialog, false),
            child: Text(MaterialLocalizations.of(dialog).cancelButtonLabel),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(dialog, true),
            child: Text(s.logout),
          ),
        ],
      ),
    );
    if (mounted && confirmed == true && _step == _Step.chats) {
      await _run(widget.client.telegramLogout, logout: true);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_step == _Step.chats) {
      return _Chats(
        siteTitle: widget.siteTitle,
        sidebar: widget.sidebar,
        shellBuilder: widget.shellBuilder,
        settingsBuilder: widget.settingsBuilder,
        bubbleStage: widget.bubbleStage,
        bubbleFocused: widget.bubbleFocused,
        client: widget.client,
        workspaceController: widget.workspaceController,
        dispatcher: widget.dispatcher,
        embedded: widget.embedded,
        onOpenWorkInReader: widget.onOpenWorkInReader,
        onHandoffWorks: widget.onHandoffWorks,
        settingsStore: widget.settingsStore,
        topBarBubble: widget.topBarBubble,
        onSync: widget.onSync,
        onOpenSettings: widget.onOpenSettings,
        onOpenLayoutPopover: widget.onOpenLayoutPopover,
        desktopMoreMenu: widget.desktopMoreMenu,
        initialGlobalSearchQuery: widget.initialGlobalSearchQuery,
        initialChannelSearchId: widget.initialChannelSearchId,
        initialChannelSearchTitle: widget.initialChannelSearchTitle,
        initialChannelSearchQuery: widget.initialChannelSearchQuery,
        autoOpenSearchResultsInBubble: widget.autoOpenSearchResultsInBubble,
        initialChannelSearchKind: widget.initialChannelSearchKind,
        logout: _logout,
        expired: () => setState(() {
          _step = _Step.phone;
          _error = 'AUTHENTICATION_REQUIRED';
        }),
      );
    }
    if (_showingSettings && widget.settingsBuilder != null) {
      return _siteFrame(
        context: context,
        sidebar: widget.sidebar,
        shellBuilder: widget.shellBuilder,
        bubbleStage: widget.bubbleStage,
        bubbleFocused: widget.bubbleFocused,
        settingsStore: widget.settingsStore,
        section: PtiloTelegramSection.settings,
        select: (value) => setState(
          () => _showingSettings = value == PtiloTelegramSection.settings,
        ),
        child: widget.settingsBuilder!(context),
      );
    }
    final uiStrings = _ptiloTelegramStrings(context);
    final stage = switch (_step) {
      _Step.status => TelegramAuthStage.checking,
      _Step.phone => TelegramAuthStage.signedOut,
      _Step.code => TelegramAuthStage.codeRequired,
      _Step.password => TelegramAuthStage.passwordRequired,
      _Step.chats => TelegramAuthStage.authenticated,
    };
    final isEmbedded =
        widget.embedded || VenireViewportScope.inSwimlaneOf(context);
    return _siteFrame(
      context: context,
      sidebar: widget.sidebar,
      shellBuilder: widget.shellBuilder,
      embedded: isEmbedded,
      bubbleStage: widget.bubbleStage,
      bubbleFocused: widget.bubbleFocused,
      settingsStore: widget.settingsStore,
      select: (value) {
        if (value == PtiloTelegramSection.settings &&
            widget.settingsBuilder != null) {
          setState(() => _showingSettings = true);
        }
      },
      child: ColoredBox(
        color: Theme.of(context).colorScheme.surfaceContainer,
        child: SafeArea(
          top: !isEmbedded && VenireWindowChromeScope.topInsetOf(context) <= 0,
          child: TelegramAuthPane(
            stage: stage,
            phoneController: _input,
            codeController: _input,
            passwordController: _input,
            busy: _busy,
            error: _error == null ? null : _errorText(context, _error!),
            onRequestCode: _submit,
            onSubmitCode: _submit,
            onSubmitPassword: _submit,
            onBackToPhone: () {
              _input.clear();
              setState(() {
                _step = _Step.phone;
                _error = null;
              });
            },
            strings: uiStrings,
          ),
        ),
      ),
    );
  }
}
