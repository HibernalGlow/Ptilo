import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_media_player/venire_media_player.dart';

import '../detail/ptilo_detail_presentation.dart';
import 'telegram_strings.dart';

part 'telegram_chats.dart';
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

typedef TelegramSidebarBuilder = Widget Function(
  bool? messages,
  ValueChanged<bool> select,
);

Widget _siteFrame({
  required TelegramSidebarBuilder? sidebar,
  required Widget child,
  bool? messages,
  ValueChanged<bool>? select,
}) => Row(
  children: [
    if (sidebar != null) sidebar(messages, (value) => select?.call(value)),
    Expanded(key: const ValueKey('telegram-content'), child: child),
  ],
);

class PtiloTelegramPage extends StatefulWidget {
  const PtiloTelegramPage({
    super.key,
    required this.client,
    this.siteTitle,
    this.sidebar,
  });
  final TelegramSidebarBuilder? sidebar;
  final Widget? siteTitle;
  final PtiloCoreClient client;

  @override
  State<PtiloTelegramPage> createState() => _PtiloTelegramPageState();
}

enum _Step { status, phone, code, password, chats }

class _PtiloTelegramPageState extends State<PtiloTelegramPage> {
  final _input = TextEditingController();
  _Step _step = _Step.status;
  bool _busy = false;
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
        client: widget.client,
        logout: _logout,
        expired: () => setState(() {
          _step = _Step.phone;
          _error = 'AUTHENTICATION_REQUIRED';
        }),
      );
    }
    final s = context.t.ptilo;
    final theme = Theme.of(context);
    final phone = _step == _Step.phone;
    final password = _step == _Step.password;
    final gap = context.gap;
    return _siteFrame(
      sidebar: widget.sidebar,
      child: Scaffold(
        appBar: AppBar(title: widget.siteTitle ?? Text(s.title)),
        body: SafeArea(
          child: Center(
            child: SingleChildScrollView(
              padding: EdgeInsets.all(gap * 2),
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 420),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  spacing: gap * 2,
                  children: [
                    Icon(
                      Icons.telegram,
                      size: kToolbarHeight,
                      color: theme.colorScheme.primary,
                    ),
                    Text(
                      s.signIn,
                      style: theme.textTheme.headlineSmall,
                      textAlign: TextAlign.center,
                    ),
                    if (_step != _Step.status) ...[
                      Text(
                        s.notice,
                        style: theme.textTheme.bodyMedium?.copyWith(
                          color: theme.colorScheme.onSurfaceVariant,
                        ),
                      ),
                      TextField(
                        key: ValueKey(_step),
                        controller: _input,
                        enabled: !_busy,
                        obscureText: password,
                        enableIMEPersonalizedLearning: false,
                        autocorrect: false,
                        enableSuggestions: false,
                        keyboardType: phone
                            ? TextInputType.phone
                            : password
                            ? TextInputType.visiblePassword
                            : TextInputType.number,
                        decoration: venireInputDecoration(
                          context,
                          labelText: phone
                              ? s.phone
                              : password
                              ? s.password
                              : s.code,
                          prefixIcon: Icon(
                            phone
                                ? Icons.phone_outlined
                                : password
                                ? Icons.lock_outline
                                : Icons.pin_outlined,
                          ),
                        ),
                        onSubmitted: (_) => _submit(),
                      ),
                    ],
                    if (_error != null) _ErrorLabel(_error!),
                    if (_busy)
                      const LinearProgressIndicator()
                    else if (_step == _Step.status)
                      FilledButton(
                        onPressed: () => _run(widget.client.telegramStatus),
                        child: Text(s.check),
                      )
                    else ...[
                      ValueListenableBuilder(
                        valueListenable: _input,
                        builder: (_, value, child) => FilledButton(
                          onPressed: value.text.trim().isEmpty ? null : _submit,
                          child: child,
                        ),
                        child: Text(phone ? s.request : s.submit),
                      ),
                      if (!phone)
                        TextButton(
                          onPressed: () {
                            _input.clear();
                            setState(() {
                              _step = _Step.phone;
                              _error = null;
                            });
                          },
                          child: Text(s.restart),
                        ),
                    ],
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _ErrorLabel extends StatelessWidget {
  const _ErrorLabel(this.code);
  final String code;

  @override
  Widget build(BuildContext context) => Semantics(
    liveRegion: true,
    child: Text(
      _errorText(context, code),
      style: TextStyle(color: Theme.of(context).colorScheme.error),
    ),
  );
}

class _LoadState extends StatelessWidget {
  const _LoadState({
    required this.busy,
    required this.error,
    required this.retry,
    required this.empty,
  });
  final bool busy;
  final String? error;
  final VoidCallback retry;
  final String empty;

  @override
  Widget build(BuildContext context) => Center(
    child: SingleChildScrollView(
      padding: EdgeInsets.all(context.gap * 2),
      child: busy
          ? const CircularProgressIndicator()
          : error == null
          ? Text(empty)
          : Column(
              children: [
                _ErrorLabel(error!),
                TextButton(
                  onPressed: retry,
                  child: Text(context.t.ptilo.retry),
                ),
              ],
            ),
    ),
  );
}
