import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/me/ptilo_following_users_dialog.dart'
    show ptiloPawchiveFollowEntry, showPtiloFollowingUsersDialog;
export 'package:ptilo_flutter/features/me/ptilo_me_profile_dialogs.dart'
    show showPtiloPersonalProfileDialog;

/// 多账号登录管理弹窗（全面接入 VenireDesignSystem）。
Future<void> showPtiloAuthManageDialog(
  BuildContext context,
  PtiloWorkspaceController controller,
) {
  return showVenireOverlay<void>(
    context: context,
    energyFamily: VenireEnergyAccentFamily.blue,
    builder: (_) => _PtiloAuthManageDialog(controller: controller),
  );
}

class _PtiloAuthManageDialog extends StatefulWidget {
  const _PtiloAuthManageDialog({required this.controller});

  final PtiloWorkspaceController controller;

  @override
  State<_PtiloAuthManageDialog> createState() => _PtiloAuthManageDialogState();
}

class _PtiloAuthManageDialogState extends State<_PtiloAuthManageDialog> {
  final TextEditingController _refreshTokenController = TextEditingController();
  final TextEditingController _pkceCodeController = TextEditingController();
  int _loginTab = 0;
  PtiloPkceLoginStart? _pkceSession;
  String? _statusMessage;
  bool _submitting = false;

  @override
  void dispose() {
    _refreshTokenController.dispose();
    _pkceCodeController.dispose();
    super.dispose();
  }

  Future<void> _submitRefreshToken() async {
    final token = _refreshTokenController.text.trim();
    if (token.isEmpty || _submitting) return;
    setState(() {
      _submitting = true;
      _statusMessage = null;
    });
    final err = await widget.controller.loginWithRefreshToken(token);
    if (!mounted) return;
    setState(() {
      _submitting = false;
      _statusMessage = err == null
          ? t
                .ptilo
                .refresh_token_sign_in_succeeded_all_realtime_data_streams_refreshed
          : t.ptilo.sign_in_failed_err(ph1: err);
    });
    if (err == null) _refreshTokenController.clear();
  }

  Future<void> _startPkce() async {
    final session = await widget.controller.startPkceLogin();
    if (!mounted) return;
    setState(() {
      _pkceSession = session;
      _statusMessage = session == null
          ? t.ptilo.unable_to_generate_the_pkce_sign_in_link
          : t
                .ptilo
                .pixiv_oauth_link_generated_complete_sign_in_in_the_browser_and_paste_the_callback_url_or_code;
    });
  }

  Future<void> _completePkce() async {
    final session = _pkceSession;
    final code = _pkceCodeController.text.trim();
    if (session == null || code.isEmpty || _submitting) return;
    setState(() {
      _submitting = true;
      _statusMessage = null;
    });
    final err = await widget.controller.completePkceLogin(
      codeOrCallbackUrl: code,
      codeVerifier: session.codeVerifier,
    );
    if (!mounted) return;
    setState(() {
      _submitting = false;
      _statusMessage = err == null
          ? t.ptilo.oauth_sign_in_succeeded_account_activated
          : t.ptilo.authorization_code_exchange_failed_err(ph1: err);
    });
    if (err == null) {
      _pkceCodeController.clear();
      _pkceSession = null;
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final c = widget.controller;

    return ListenableBuilder(
      listenable: c,
      builder: (context, _) {
        return VenireDialogShell(
          key: const ValueKey('ptilo_auth_manage_dialog'),
          icon: Icons.manage_accounts_rounded,
          energyFamily: VenireEnergyAccentFamily.blue,
          title: t.ptilo.pixiv_multi_account_sign_in_management,
          subtitle: 'OAuth · ${c.client.transport.transportName}',
          maxWidth: 480,
          actions: [
            IconButton.filledTonal(
              tooltip: t.ptilo.cloud_sync,
              constraints: const BoxConstraints.tightFor(width: 36, height: 36),
              padding: EdgeInsets.zero,
              onPressed: c.triggerCloudSync,
              icon: const GlyphIcon(AppGlyphs.cloudSync, size: 18),
            ),
            FilledButton.tonal(
              style: FilledButton.styleFrom(shape: const StadiumBorder()),
              onPressed: () => Navigator.of(context).pop(),
              child: Text(t.ptilo.done),
            ),
          ],
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (c.accounts.isNotEmpty) ...[
                VenireSectionHeader(
                  title: t.ptilo.account_saved_direct_kotlin_accountrepository,
                  badge: VenireBadge(
                    label: '${c.accounts.length}',
                    tone: VenireTone.primary,
                    compact: true,
                  ),
                ),
                const SizedBox(height: 6),
                for (final acc in c.accounts) ...[
                  VenireSurfaceCard(
                    variant: VenireSurfaceVariant.tonal,
                    selected: acc.isActive,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 14,
                      vertical: 12,
                    ),
                    onTap: acc.isActive
                        ? null
                        : () => c.switchAccount(acc.userId),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          children: [
                            VenireCreatorAvatar(
                              name: acc.userName,
                              size: 34,
                            ),
                            const SizedBox(width: 10),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    acc.userName,
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: textTheme.titleSmall?.copyWith(
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                  Text(
                                    '@${acc.userAccount} · UID ${acc.userId}',
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: textTheme.bodySmall?.copyWith(
                                      color: scheme.onSurfaceVariant,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                            const SizedBox(width: 8),
                            if (acc.isActive)
                              VenireBadge(
                                label: t.ptilo.currently_active,
                                icon: Icons.check_circle_rounded,
                                tone: VenireTone.primary,
                                compact: true,
                              )
                            else
                              FilledButton.tonal(
                                onPressed: () => c.switchAccount(acc.userId),
                                style: FilledButton.styleFrom(
                                  visualDensity: VisualDensity.compact,
                                  shape: const StadiumBorder(),
                                ),
                                child: Text(t.ptilo.s_switch),
                              ),
                          ],
                        ),
                        const SizedBox(height: 8),
                        Row(
                          children: [
                            const SizedBox(width: 44),
                            FilledButton.tonalIcon(
                              onPressed: () {
                                Clipboard.setData(
                                  ClipboardData(text: 'rt_${acc.userId}'),
                                );
                                setState(
                                  () => _statusMessage = t
                                      .ptilo
                                      .config_json_copied_to_clipboard,
                                );
                              },
                              style: FilledButton.styleFrom(
                                visualDensity: VisualDensity.compact,
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 12,
                                  vertical: 4,
                                ),
                                minimumSize: const Size(0, 28),
                                shape: const StadiumBorder(),
                              ),
                              icon: const GlyphIcon(AppGlyphs.copy, size: 13),
                              label: Text(t.ptilo.copy),
                            ),
                            const SizedBox(width: 8),
                            TextButton(
                              onPressed: () => c.client
                                  .removeAccount(acc.userId)
                                  .then((_) => c.hydrateFromBackend()),
                              style: TextButton.styleFrom(
                                visualDensity: VisualDensity.compact,
                                minimumSize: const Size(0, 28),
                              ),
                              child: Text(t.ptilo.cancel),
                            ),
                          ],
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 8),
                ],
                const VenireDivider(height: 18),
              ],
              ConnectedButtonGroup.singleSelect<int>(
                size: ConnectedButtonSize.s,
                equalWidth: true,
                selected: _loginTab,
                onChanged: (idx) => setState(() => _loginTab = idx),
                options: [
                  ConnectedButtonOption<int>(
                    value: 0,
                    icon: const GlyphIcon(AppGlyphs.link, size: 15),
                    label: Text(t.ptilo.generate_pkce_oauth_sign_in_link),
                  ),
                  ConnectedButtonOption<int>(
                    value: 1,
                    icon: const GlyphIcon(AppGlyphs.key, size: 15),
                    label: Text(t.ptilo.token_sign_in),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              if (_loginTab == 0) ...[
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    FilledButton.tonalIcon(
                      onPressed: _startPkce,
                      style: FilledButton.styleFrom(
                        shape: const StadiumBorder(),
                      ),
                      icon: const GlyphIcon(AppGlyphs.link, size: 15),
                      label: Text(t.ptilo.generate_pkce_oauth_sign_in_link),
                    ),
                    if (_pkceSession != null)
                      OutlinedButton.icon(
                        style: OutlinedButton.styleFrom(
                          shape: const StadiumBorder(),
                        ),
                        onPressed: () => Clipboard.setData(
                          ClipboardData(text: _pkceSession!.loginUrl),
                        ),
                        icon: const GlyphIcon(AppGlyphs.copy, size: 15),
                        label: Text(t.ptilo.copy_sign_in_link),
                      ),
                  ],
                ),
                if (_pkceSession != null) ...[
                  const SizedBox(height: 10),
                  VenireSurfaceCard(
                    variant: VenireSurfaceVariant.outlined,
                    padding: const EdgeInsets.all(10),
                    pressFeedback: false,
                    child: SelectableText(
                      _pkceSession!.loginUrl,
                      style: textTheme.labelSmall?.copyWith(
                        color: scheme.primary,
                      ),
                    ),
                  ),
                  const SizedBox(height: 10),
                  Row(
                    children: [
                      Expanded(
                        child: TextField(
                          controller: _pkceCodeController,
                          decoration: venireInputDecoration(
                            context,
                            hintText: t
                                .ptilo
                                .paste_the_browser_callback_url_or_authorization_code,
                          ),
                        ),
                      ),
                      const SizedBox(width: 8),
                      FilledButton.tonal(
                        style: FilledButton.styleFrom(
                          shape: const StadiumBorder(),
                        ),
                        onPressed: _submitting ? null : _completePkce,
                        child: Text(t.ptilo.finish_sign_in),
                      ),
                    ],
                  ),
                ],
              ] else ...[
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        key: const ValueKey('ptilo_auth_refresh_token_input'),
                        controller: _refreshTokenController,
                        obscureText: true,
                        decoration: venireInputDecoration(
                          context,
                          prefixIcon: const Padding(
                            padding: EdgeInsets.only(left: 10, right: 4),
                            child: GlyphIcon(AppGlyphs.key, size: 16),
                          ),
                          hintText: t
                              .ptilo
                              .paste_a_pixiv_refresh_token_for_quick_sign_in,
                        ),
                      ),
                    ),
                    const SizedBox(width: 8),
                    FilledButton(
                      style: FilledButton.styleFrom(
                        shape: const StadiumBorder(),
                      ),
                      onPressed: _submitting ? null : _submitRefreshToken,
                      child: Text(t.ptilo.token_sign_in),
                    ),
                  ],
                ),
              ],
              if (_statusMessage != null) ...[
                const SizedBox(height: 12),
                VenireStatusBanner(
                  title: _statusMessage!,
                  icon: Icons.info_outline_rounded,
                  tone: VenireTone.primary,
                ),
              ],
            ],
          ),
        );
      },
    );
  }
}
