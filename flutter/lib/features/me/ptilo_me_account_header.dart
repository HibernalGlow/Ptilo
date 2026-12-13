part of 'ptilo_me_page.dart';

class _MeCompactAccountHeader extends StatelessWidget {
  const _MeCompactAccountHeader({
    required this.controller,
    required this.site,
    required this.isPhone,
    required this.onOpenAuth,
    required this.onOpenProfile,
    required this.onOpenSettings,
  });

  final PtiloWorkspaceController controller;
  final PtiloActiveSiteContext site;
  final bool isPhone;
  final VoidCallback onOpenAuth;
  final VoidCallback onOpenProfile;
  final VoidCallback onOpenSettings;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final isExternal = site.isExternal;
    final accent = site.accentColor ?? scheme.primary;
    final profile = controller.resolvedActiveAccountProfile;
    final isAuthenticated = isExternal
        ? site.hasCredentials
        : profile.authenticated;
    final displayName = isExternal ? site.displayName : profile.displayName;
    final statusLabel = isExternal
        ? (site.hasCredentials ? '已配置凭据' : '匿名浏览')
        : (isAuthenticated ? t.ptilo.signed_in : t.ptilo.not_signed_in);
    final subtitleText = isExternal
        ? '${site.subtitle} · ${site.credentialSummary}'
        : (isAuthenticated
              ? (profile.accountHandle.isNotEmpty
                    ? '@${profile.accountHandle} · UID ${profile.userId ?? ''}'
                    : (profile.userId != null
                          ? 'UID ${profile.userId}'
                          : t.ptilo.pixiv_user))
              : t.ptilo
                    .shares_multi_account_sign_in_with_desktop_cli_controller_client_transport_transportname(
                      ph1: controller.client.transport.transportName,
                    ));

    return Material(
      key: const ValueKey('me_compact_account_header'),
      color: scheme.surfaceContainerLow,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(28),
        side: BorderSide(color: scheme.outlineVariant.withValues(alpha: 0.28)),
      ),
      clipBehavior: Clip.antiAlias,
      child: Stack(
        children: [
          Positioned(
            right: -22,
            top: -28,
            child: IgnorePointer(
              child: M3EShapeContainer(
                kind: M3EShapeKind.flower,
                width: isPhone ? 116 : 148,
                height: isPhone ? 116 : 148,
                color: scheme.primaryContainer.withValues(alpha: 0.24),
                child: const SizedBox.shrink(),
              ),
            ),
          ),
          Padding(
            padding: EdgeInsets.symmetric(
              horizontal: isPhone ? 16 : 22,
              vertical: isPhone ? 16 : 20,
            ),
            child: Column(
              children: [
                Row(
                  children: [
                    GestureDetector(
                      onTap: isAuthenticated ? onOpenProfile : onOpenAuth,
                      child: M3EShapeContainer(
                        kind: M3EShapeKind.cookie9Sided,
                        width: isPhone ? 54 : 60,
                        height: isPhone ? 54 : 60,
                        color: isExternal
                            ? accent.withValues(alpha: 0.18)
                            : scheme.primaryContainer,
                        child: isExternal
                            ? Center(
                                child: Text(
                                  displayName
                                      .substring(
                                        0,
                                        displayName.length.clamp(0, 2),
                                      )
                                      .toUpperCase(),
                                  style: Theme.of(context).textTheme.titleMedium
                                      ?.copyWith(
                                        color: accent,
                                        fontWeight: FontWeight.w900,
                                      ),
                                ),
                              )
                            : PtiloAvatarImage(
                                url: profile.avatarUrl,
                                name: isAuthenticated
                                    ? profile.displayName
                                    : t.ptilo.guest,
                                client: controller.client,
                                size: isPhone ? 54 : 60,
                              ),
                      ),
                    ),
                    SizedBox(width: isPhone ? 12 : 16),
                    Expanded(
                      flex: 2,
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Flexible(
                                child: Text(
                                  displayName,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style:
                                      (isPhone
                                              ? Theme.of(context)
                                                    .textTheme
                                                    .titleMedium
                                              : Theme.of(context)
                                                    .textTheme
                                                    .titleLarge)
                                          ?.copyWith(
                                            fontWeight: FontWeight.w800,
                                          ),
                                ),
                              ),
                              const SizedBox(width: 8),
                              Container(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 8,
                                  vertical: 2,
                                ),
                                decoration: BoxDecoration(
                                  color: isAuthenticated
                                      ? scheme.primaryContainer
                                      : scheme.surfaceContainerHighest,
                                  borderRadius: BorderRadius.circular(999),
                                ),
                                child: Text(
                                  statusLabel,
                                  style: Theme.of(context).textTheme.labelSmall
                                      ?.copyWith(
                                        color: isAuthenticated
                                            ? scheme.onPrimaryContainer
                                            : scheme.onSurfaceVariant,
                                        fontWeight: FontWeight.w700,
                                      ),
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 3),
                          Text(
                            subtitleText,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: Theme.of(context).textTheme.bodySmall
                                ?.copyWith(color: scheme.onSurfaceVariant),
                          ),
                        ],
                      ),
                    ),
                    if (!isPhone) ...[
                      const SizedBox(width: 12),
                      Flexible(
                        flex: 3,
                        child: Wrap(
                          alignment: WrapAlignment.end,
                          spacing: 8,
                          runSpacing: 4,
                          children: [
                            FilledButton.tonalIcon(
                              key: const ValueKey('me_header_settings_button'),
                              onPressed: onOpenSettings,
                              style: FilledButton.styleFrom(
                                shape: const StadiumBorder(),
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 14,
                                  vertical: 10,
                                ),
                              ),
                              icon: const GlyphIcon(
                                AppGlyphs.settings,
                                fill: 1.0,
                                size: 16,
                              ),
                              label: Text(t.ptilo.settings),
                            ),
                            if (!isExternal || site.baseUrl.isNotEmpty)
                              FilledButton.tonalIcon(
                                onPressed: onOpenProfile,
                                style: FilledButton.styleFrom(
                                  shape: const StadiumBorder(),
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 16,
                                    vertical: 10,
                                  ),
                                ),
                                icon: GlyphIcon(
                                  isExternal
                                      ? AppGlyphs.openExternal
                                      : AppGlyphs.account,
                                  size: 16,
                                ),
                                label: Text(
                                  isExternal ? '原站主页' : t.ptilo.homepage,
                                ),
                              ),
                            FilledButton(
                              key: const ValueKey('me_header_auth_button'),
                              onPressed: onOpenAuth,
                              style: FilledButton.styleFrom(
                                shape: const StadiumBorder(),
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 18,
                                  vertical: 10,
                                ),
                              ),
                              child: Text(
                                isExternal
                                    ? (isAuthenticated ? '站点凭据' : '配置凭据')
                                    : (isAuthenticated
                                          ? t.ptilo.switch_account
                                          : t.ptilo.sign_in_now),
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ],
                ),
                if (isPhone) ...[
                  const SizedBox(height: 14),
                  Row(
                    children: [
                      Expanded(
                        child: FilledButton.tonalIcon(
                          onPressed: onOpenProfile,
                          style: FilledButton.styleFrom(
                            shape: const StadiumBorder(),
                            padding: const EdgeInsets.symmetric(vertical: 11),
                          ),
                          icon: GlyphIcon(
                            isExternal
                                ? AppGlyphs.openExternal
                                : AppGlyphs.account,
                            size: 16,
                          ),
                          label: Text(isExternal ? '原站主页' : '个人主页'),
                        ),
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: FilledButton(
                          key: const ValueKey('me_header_auth_button'),
                          onPressed: onOpenAuth,
                          style: FilledButton.styleFrom(
                            shape: const StadiumBorder(),
                            padding: const EdgeInsets.symmetric(vertical: 11),
                          ),
                          child: Text(
                            isExternal
                                ? (isAuthenticated ? '站点凭据' : '配置凭据')
                                : (isAuthenticated
                                      ? t.ptilo.switch_account
                                      : t.ptilo.sign_in_now),
                          ),
                        ),
                      ),
                    ],
                  ),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}
