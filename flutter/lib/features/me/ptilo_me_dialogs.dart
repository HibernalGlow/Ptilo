import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_creator_index.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/me/ptilo_me_profile_dialogs.dart'
    show showPtiloPersonalProfileDialog;

/// 1:1 对齐原版 `AuthManageDialog`（`56_dialog_auth_manage.png`）。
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

/// 1:1 对齐原版 `PtiloFollowingUsersDialog`（`58_dialog_following_users.png`）。
Future<void> showPtiloFollowingUsersDialog(
  BuildContext context,
  PtiloWorkspaceController controller,
) {
  return showVenireOverlay<void>(
    context: context,
    energyFamily: VenireEnergyAccentFamily.cyan,
    builder: (_) => _PtiloFollowingUsersDialog(controller: controller),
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
        return Dialog(
          key: const ValueKey('ptilo_auth_manage_dialog'),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(28),
          ),
          backgroundColor: scheme.surfaceContainerHigh,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 460),
            child: SingleChildScrollView(
              padding: const EdgeInsets.fromLTRB(22, 22, 22, 16),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Row(
                    children: [
                      Expanded(
                        child: Text(
                          t.ptilo.pixiv_multi_account_sign_in_management,
                          style: textTheme.headlineSmall?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                      IconButton(
                        tooltip: t.ptilo.cloud_sync,
                        onPressed: c.triggerCloudSync,
                        icon: const Icon(Icons.cloud_sync_rounded, size: 20),
                      ),
                    ],
                  ),
                  const SizedBox(height: 10),
                  if (c.accounts.isNotEmpty) ...[
                    Text(
                      t.ptilo.account_saved_direct_kotlin_accountrepository,
                      style: textTheme.labelLarge?.copyWith(
                        color: scheme.primary,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(height: 8),
                    for (final acc in c.accounts) ...[
                      Material(
                        color: acc.isActive
                            ? scheme.primaryContainer.withValues(alpha: 0.72)
                            : scheme.surfaceContainerLowest,
                        shape: RoundedRectangleBorder(
                          borderRadius: BorderRadius.circular(18),
                          side: BorderSide(
                            color: acc.isActive
                                ? scheme.primary.withValues(alpha: 0.25)
                                : scheme.outlineVariant.withValues(alpha: 0.2),
                          ),
                        ),
                        child: InkWell(
                          borderRadius: BorderRadius.circular(18),
                          onTap: acc.isActive
                              ? null
                              : () => c.switchAccount(acc.userId),
                          child: Padding(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 14,
                              vertical: 12,
                            ),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Row(
                                  children: [
                                    Icon(
                                      Icons.sync_alt_rounded,
                                      size: 16,
                                      color: scheme.onSurfaceVariant,
                                    ),
                                    const SizedBox(width: 10),
                                    Expanded(
                                      child: Column(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.start,
                                        children: [
                                          Text(
                                            acc.userName,
                                            style: textTheme.titleSmall
                                                ?.copyWith(
                                                  fontWeight: FontWeight.w700,
                                                ),
                                          ),
                                          Text(
                                            '@${acc.userAccount} · UID ${acc.userId}',
                                            style: textTheme.bodySmall
                                                ?.copyWith(
                                                  color:
                                                      scheme.onSurfaceVariant,
                                                ),
                                          ),
                                        ],
                                      ),
                                    ),
                                    if (acc.isActive)
                                      Container(
                                        padding: const EdgeInsets.symmetric(
                                          horizontal: 8,
                                          vertical: 3,
                                        ),
                                        decoration: BoxDecoration(
                                          color: scheme.primary,
                                          borderRadius: BorderRadius.circular(
                                            999,
                                          ),
                                        ),
                                        child: Text(
                                          t.ptilo.currently_active,
                                          style: textTheme.labelSmall?.copyWith(
                                            color: scheme.onPrimary,
                                            fontWeight: FontWeight.w700,
                                          ),
                                        ),
                                      )
                                    else
                                      FilledButton.tonal(
                                        onPressed: () =>
                                            c.switchAccount(acc.userId),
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
                                    const SizedBox(width: 26),
                                    FilledButton.tonal(
                                      onPressed: () {
                                        Clipboard.setData(
                                          ClipboardData(
                                            text: 'rt_${acc.userId}',
                                          ),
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
                                      child: Text(t.ptilo.copy),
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
                        ),
                      ),
                      const SizedBox(height: 8),
                    ],
                  ],
                  const Divider(height: 20),
                  ConnectedButtonGroup.singleSelect<int>(
                    size: ConnectedButtonSize.s,
                    equalWidth: true,
                    selected: _loginTab,
                    onChanged: (idx) => setState(() => _loginTab = idx),
                    options: [
                      ConnectedButtonOption<int>(
                        value: 0,
                        label: Text(t.ptilo.generate_pkce_oauth_sign_in_link),
                      ),
                      ConnectedButtonOption<int>(
                        value: 1,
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
                        FilledButton.tonal(
                          onPressed: _startPkce,
                          style: FilledButton.styleFrom(
                            shape: const StadiumBorder(),
                          ),
                          child: Text(t.ptilo.generate_pkce_oauth_sign_in_link),
                        ),
                        if (_pkceSession != null)
                          OutlinedButton.icon(
                            onPressed: () => Clipboard.setData(
                              ClipboardData(text: _pkceSession!.loginUrl),
                            ),
                            icon: const Icon(Icons.copy_rounded, size: 15),
                            label: Text(t.ptilo.copy_sign_in_link),
                          ),
                      ],
                    ),
                    if (_pkceSession != null) ...[
                      const SizedBox(height: 8),
                      SelectableText(
                        _pkceSession!.loginUrl,
                        style: textTheme.labelSmall?.copyWith(
                          color: scheme.primary,
                        ),
                      ),
                      const SizedBox(height: 8),
                      Row(
                        children: [
                          Expanded(
                            child: TextField(
                              controller: _pkceCodeController,
                              decoration: InputDecoration(
                                isDense: true,
                                hintText: t
                                    .ptilo
                                    .paste_the_browser_callback_url_or_authorization_code,
                                border: const OutlineInputBorder(),
                              ),
                            ),
                          ),
                          const SizedBox(width: 8),
                          FilledButton.tonal(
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
                            key: const ValueKey(
                              'ptilo_auth_refresh_token_input',
                            ),
                            controller: _refreshTokenController,
                            obscureText: true,
                            decoration: InputDecoration(
                              isDense: true,
                              hintText: t
                                  .ptilo
                                  .paste_a_pixiv_refresh_token_for_quick_sign_in,
                              border: const OutlineInputBorder(),
                            ),
                          ),
                        ),
                        const SizedBox(width: 8),
                        FilledButton(
                          onPressed: _submitting ? null : _submitRefreshToken,
                          child: Text(t.ptilo.token_sign_in),
                        ),
                      ],
                    ),
                  ],
                  if (_statusMessage != null) ...[
                    const SizedBox(height: 10),
                    Text(
                      _statusMessage!,
                      style: textTheme.bodySmall?.copyWith(
                        color: scheme.primary,
                      ),
                    ),
                  ],
                  const Divider(height: 22),
                  Row(
                    children: [
                      Expanded(
                        child: Text(
                          'OAuth · ${c.client.transport.transportName}',
                          style: textTheme.bodySmall?.copyWith(
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ),
                      TextButton(
                        onPressed: () => Navigator.of(context).pop(),
                        child: Text(t.ptilo.done),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ),
        );
      },
    );
  }
}

class _PtiloFollowingUsersDialog extends StatefulWidget {
  const _PtiloFollowingUsersDialog({required this.controller});

  final PtiloWorkspaceController controller;

  @override
  State<_PtiloFollowingUsersDialog> createState() =>
      _PtiloFollowingUsersDialogState();
}

class _PtiloFollowingUsersDialogState
    extends State<_PtiloFollowingUsersDialog> {
  String _query = '';
  int _restrictIdx = 0;
  bool _mirrorMode = true;
  bool _oldestFirst = false;
  List<({String id, String name, int worksCount, String cover})>? _rustArtists;
  int _lastQuerySig = -1;

  Future<void> _syncArtistsFromRust(List<PtiloArtworkItem> pool) async {
    final sig = Object.hash(_query, _restrictIdx, pool.length);
    if (sig == _lastQuerySig) return;
    _lastQuerySig = sig;
    if (pool.isEmpty) {
      if (_rustArtists != null && _rustArtists!.isNotEmpty) {
        setState(() => _rustArtists = const []);
      }
      return;
    }
    try {
      final res = await widget.controller.client.filterLibraryItemsRust(
        section: 'following',
        query: _query,
        items: [
          for (final a in pool)
            {
              'id': a.id,
              'numericId': a.numericId,
              'title': a.title,
              'authorId': a.artistId,
              'authorName': a.artistName,
              'workType': a.mediaType.apiValue,
              'tags': a.tags,
              'bookmarks': a.bookmarkCount,
            },
        ],
      );
      final rawArtists = res['artists'] as List<Object?>? ?? const [];
      if (!mounted) return;
      setState(() {
        _rustArtists = [
          for (final entry in rawArtists.whereType<Map<String, Object?>>())
            (
              id: (entry['artistId'] as String?) ?? '',
              name: (entry['artistName'] as String?) ?? '',
              worksCount: (entry['worksCount'] as num?)?.toInt() ?? 1,
              cover: '',
            ),
        ];
      });
    } catch (_) {
      // Loopback fallback handled synchronously in build().
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final c = widget.controller;
    final width = VenireViewportScope.widthOf(context);
    final isPhone = width < 600;
    final dlgWidth = isPhone ? width * 0.96 : math.min(width * 0.84, 1080.0);
    final dlgHeight =
        MediaQuery.sizeOf(context).height * (isPhone ? 0.88 : 0.88);

    final followedSet = c.followedArtistIds;
    final pool = followedSet.isEmpty
        ? const <PtiloArtworkItem>[]
        : [
            ...c.activeFollowingList,
            for (final a in c.knownArtworksPool)
              if (followedSet.contains(a.artistId)) a,
          ];
    _syncArtistsFromRust(pool);

    final fallbackMap = <String, (String name, int worksCount, String cover)>{};
    for (final art in pool) {
      final prev = fallbackMap[art.artistId];
      if (prev == null) {
        fallbackMap[art.artistId] = (art.artistName, 1, art.previewUrl);
      } else {
        fallbackMap[art.artistId] = (prev.$1, prev.$2 + 1, prev.$3);
      }
    }
    var filtered =
        (pool.isEmpty
            ? const <({String id, String name, int worksCount, String cover})>[]
            : _rustArtists) ??
        fallbackMap.entries
            .where((e) {
              if (_query.trim().isEmpty) return true;
              final q = _query.trim().toLowerCase();
              return e.value.$1.toLowerCase().contains(q) ||
                  e.key.toLowerCase().contains(q);
            })
            .map(
              (e) => (
                id: e.key,
                name: e.value.$1,
                worksCount: e.value.$2,
                cover: e.value.$3,
              ),
            )
            .toList(growable: false);
    if (_oldestFirst && filtered.length > 1) {
      filtered = filtered.reversed.toList(growable: false);
    }
    // Imported Pawchive creators (`booru:pawchive:<service>:<id>`) may have no
    // loaded works yet; list them with their Pawchive avatar.
    final listed = {for (final e in filtered) e.id};
    final q = _query.trim().toLowerCase();
    final imported = [
      for (final h in followedSet)
        if (h.startsWith('booru:pawchive:') &&
            !listed.contains(h) &&
            (q.isEmpty ||
                h.toLowerCase().contains(q) ||
                (ptiloPawchiveCreatorNames[h] ?? '').toLowerCase().contains(q)))
          ptiloPawchiveFollowEntry(h),
    ].whereType<({String id, String name, int worksCount, String cover})>();
    if (imported.isNotEmpty) filtered = [...filtered, ...imported];

    return Dialog(
      key: const ValueKey('ptilo_following_users_dialog'),
      insetPadding: EdgeInsets.symmetric(
        horizontal: isPhone ? 8 : 24,
        vertical: isPhone ? 16 : 24,
      ),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(28)),
      backgroundColor: scheme.surface,
      child: SizedBox(
        width: dlgWidth,
        height: dlgHeight,
        child: Padding(
          padding: EdgeInsets.all(isPhone ? 14 : 24),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          '关注的创作者',
                          style: textTheme.headlineSmall?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          _mirrorMode
                              ? '本地镜像 · 支持按昵称、账号和作品标签全量筛选'
                              : t
                                    .ptilo
                                    .public_private_followed_artist_management,
                          style: textTheme.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                  IconButton.filledTonal(
                    onPressed: () => Navigator.of(context).pop(),
                    icon: const Icon(Icons.close_rounded, size: 18),
                    tooltip: t.ptilo.close,
                  ),
                ],
              ),
              const SizedBox(height: 12),
              Material(
                color: scheme.surfaceContainerLow,
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(20),
                ),
                child: Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 12,
                    vertical: 10,
                  ),
                  child: Column(
                    children: [
                      Row(
                        children: [
                          ConnectedButtonGroup.singleSelect<int>(
                            size: isPhone
                                ? ConnectedButtonSize.xs
                                : ConnectedButtonSize.s,
                            selected: _restrictIdx,
                            onChanged: (idx) =>
                                setState(() => _restrictIdx = idx),
                            options: [
                              ConnectedButtonOption<int>(
                                value: 0,
                                label: Text(t.ptilo.public_follow),
                              ),
                              ConnectedButtonOption<int>(
                                value: 1,
                                label: Text(t.ptilo.private_follow),
                              ),
                            ],
                          ),
                          const SizedBox(width: 10),
                          Expanded(
                            child: Text(
                              _mirrorMode
                                  ? '正在后台补齐 · 已同步 ${filtered.length} 位'
                                  : t.ptilo
                                        .following_feed_loaded_controller_activefollowinglist_length(
                                          ph1: filtered.length,
                                        ),
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: textTheme.labelMedium?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                            ),
                          ),
                          if (!isPhone)
                            TextButton(
                              onPressed: () =>
                                  setState(() => _mirrorMode = !_mirrorMode),
                              style: TextButton.styleFrom(
                                visualDensity: VisualDensity.compact,
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 10,
                                ),
                              ),
                              child: Text(
                                _mirrorMode ? '在线列表' : '本地镜像',
                                style: textTheme.labelMedium?.copyWith(
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                            ),
                          IconButton.filledTonal(
                            onPressed: () => c.loadFollowingFeed(refresh: true),
                            icon: const Icon(Icons.refresh_rounded, size: 16),
                            constraints: const BoxConstraints.tightFor(
                              width: 32,
                              height: 32,
                            ),
                            padding: EdgeInsets.zero,
                          ),
                        ],
                      ),
                      const SizedBox(height: 8),
                      ClipRRect(
                        borderRadius: BorderRadius.circular(999),
                        child: SizedBox(
                          height: 2,
                          child: LinearProgressIndicator(
                            value: filtered.isEmpty ? 0.42 : 1.0,
                            backgroundColor: scheme.surfaceContainerHighest,
                          ),
                        ),
                      ),
                      const SizedBox(height: 8),
                      Row(
                        children: [
                          Expanded(
                            child: TextField(
                              onChanged: (v) => setState(() => _query = v),
                              decoration: InputDecoration(
                                isDense: true,
                                filled: true,
                                fillColor: scheme.surfaceContainerHigh,
                                prefixIcon: const Icon(
                                  Icons.search_rounded,
                                  size: 18,
                                ),
                                hintText: isPhone
                                    ? '搜索画师昵称、UID 或标签...'
                                    : '搜索画师昵称、@账号、UID 或近期作品标签...',
                                border: OutlineInputBorder(
                                  borderRadius: BorderRadius.circular(999),
                                  borderSide: BorderSide.none,
                                ),
                                contentPadding: const EdgeInsets.symmetric(
                                  horizontal: 12,
                                  vertical: 8,
                                ),
                              ),
                            ),
                          ),
                          if (!isPhone) ...[
                            const SizedBox(width: 8),
                            OutlinedButton(
                              onPressed: () =>
                                  setState(() => _oldestFirst = !_oldestFirst),
                              style: OutlinedButton.styleFrom(
                                visualDensity: VisualDensity.compact,
                                shape: const StadiumBorder(),
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 14,
                                  vertical: 8,
                                ),
                              ),
                              child: Text(_oldestFirst ? '最早关注' : '最近关注'),
                            ),
                            const SizedBox(width: 6),
                            FilledButton.tonalIcon(
                              onPressed: () =>
                                  c.loadFollowingFeed(refresh: true),
                              style: FilledButton.styleFrom(
                                visualDensity: VisualDensity.compact,
                                shape: const StadiumBorder(),
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 12,
                                  vertical: 8,
                                ),
                              ),
                              icon: const Icon(Icons.tune_rounded, size: 15),
                              label: const Text('筛选'),
                            ),
                          ],
                        ],
                      ),
                    ],
                  ),
                ),
              ),
              const SizedBox(height: 12),
              Expanded(
                child: filtered.isEmpty
                    ? Center(
                        child: ConstrainedBox(
                          constraints: const BoxConstraints(maxWidth: 360),
                          child: Material(
                            color: scheme.surfaceContainerLow,
                            shape: RoundedRectangleBorder(
                              borderRadius: BorderRadius.circular(24),
                            ),
                            child: Padding(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 28,
                                vertical: 32,
                              ),
                              child: Column(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  M3EShapeContainer(
                                    kind: M3EShapeKind.cookie9Sided,
                                    width: 48,
                                    height: 48,
                                    color: scheme.tertiaryContainer,
                                    child: Icon(
                                      Icons.refresh_rounded,
                                      color: scheme.onTertiaryContainer,
                                    ),
                                  ),
                                  const SizedBox(height: 16),
                                  Text(
                                    _mirrorMode
                                        ? '本地镜像尚无关注画师'
                                        : t.ptilo.no_followed_artists_yet,
                                    textAlign: TextAlign.center,
                                    style: textTheme.titleMedium?.copyWith(
                                      fontWeight: FontWeight.w800,
                                    ),
                                  ),
                                  const SizedBox(height: 8),
                                  Text(
                                    '正在后台静默同步你的关注列表，稍候自动显示。',
                                    textAlign: TextAlign.center,
                                    style: textTheme.bodySmall?.copyWith(
                                      color: scheme.onSurfaceVariant,
                                    ),
                                  ),
                                  const SizedBox(height: 18),
                                  FilledButton(
                                    onPressed: () =>
                                        c.loadFollowingFeed(refresh: true),
                                    style: FilledButton.styleFrom(
                                      shape: const StadiumBorder(),
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 22,
                                        vertical: 10,
                                      ),
                                    ),
                                    child: Text(t.ptilo.sync_now),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ),
                      )
                    : ListView.separated(
                        itemCount: filtered.length,
                        separatorBuilder: (_, _) => const SizedBox(height: 8),
                        itemBuilder: (context, idx) {
                          final entry = filtered[idx];
                          return ListTile(
                            shape: RoundedRectangleBorder(
                              borderRadius: BorderRadius.circular(16),
                            ),
                            tileColor: scheme.surfaceContainerLow,
                            leading: PtiloAvatarImage(
                              url: entry.cover,
                              name: entry.name,
                              client: c.client,
                              size: 40,
                            ),
                            title: Text(
                              entry.name,
                              style: const TextStyle(
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                            subtitle: Text(
                              t.ptilo
                                  .uid_entry_key_loaded_entry_value_2_artworks(
                                    ph1: entry.id,
                                    ph2: entry.worksCount,
                                  ),
                            ),
                            trailing: FilledButton.tonal(
                              onPressed: () {
                                Navigator.of(context).pop();
                                c.openArtistBubble(entry.id, entry.name);
                              },
                              style: FilledButton.styleFrom(
                                shape: const StadiumBorder(),
                              ),
                              child: Text(t.ptilo.open_homepage),
                            ),
                          );
                        },
                      ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Dialog row for an imported Pawchive creator handle, or null if malformed.
({String id, String name, int worksCount, String cover})?
ptiloPawchiveFollowEntry(String handle) {
  final p = handle.split(':');
  if (p.length < 4 || p[2].isEmpty) return null;
  final id = p.sublist(3).join(':');
  if (id.isEmpty) return null;
  return (
    id: handle,
    name: ptiloPawchiveCreatorNames[handle] ?? id,
    worksCount: 0,
    cover: 'https://pawchive.pw/icons/${p[2]}/$id',
  );
}
